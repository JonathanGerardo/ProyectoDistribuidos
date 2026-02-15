package com.ipn.escom.fintech.transaction;

import com.ipn.escom.fintech.account.AccountService;
import com.ipn.escom.fintech.account.CloudSqlAccountRepository;
import com.ipn.escom.fintech.auth.JwtGenerator;
import com.ipn.escom.fintech.common.http.HttpResponseUtils;
import com.ipn.escom.fintech.common.http.JsonUtils;
import com.ipn.escom.fintech.common.model.Account;
import com.ipn.escom.fintech.common.model.Transaction;
import com.ipn.escom.fintech.common.web.WebConfig;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.lang.management.ManagementFactory;



public class TransactionServer {

    private static final String STATUS_ENDPOINT       = "/status";
    private static final String TRANSACTIONS_ENDPOINT = "/transactions";

    private final int port;
    private HttpServer server;
    private final TransactionQueue transactionQueue;
    private final AccountService accountService;
    private final JwtGenerator jwtGenerator;

    private static final String PROJECT_ID = "vibrant-fabric-483522-h9"; 
    private static final String TOPIC_IN = "transacciones-entrantes";
    private static final String SUB_IN   = "transacciones-entrantes-sub";
    private static final String TOPIC_OUT= "transacciones-confirmadas";

    public static void main(String[] args) {
        int serverPort = 8083;
        if (args.length >= 1) {
            serverPort = Integer.parseInt(args[0]);
        }

        // Repositorio y servicio de cuentas para aplicar las transacciones.
        // En producción se cambiaría InMemoryAccountRepository por BD / Cloud Storage.
        CloudSqlAccountRepository repository = new CloudSqlAccountRepository();
        AccountService accountService = new AccountService(repository);

        // Colas de entrada y de confirmación (simulan tópicos Pub/Sub)
        TransactionQueue incomingQueue  = new GcpPubSubTransactionQueue(PROJECT_ID, TOPIC_IN, SUB_IN);
        TransactionQueue confirmedQueue = new GcpPubSubTransactionQueue(PROJECT_ID, TOPIC_OUT, null);

        // Procesador de transacciones en segundo plano
        TransactionProcessor processor = new TransactionProcessor(
                incomingQueue,
                confirmedQueue,
                accountService
        );
        processor.start();

        long ttlMillis = 60 * 60 * 1000L;
        JwtGenerator jwtGenerator = new JwtGenerator("a96c93fc1270fa5ec4a093d81eec50eef29f", ttlMillis);

        TransactionServer server = new TransactionServer(serverPort, incomingQueue, accountService, jwtGenerator);
        server.startServer();

        System.out.println("TransactionServer escuchando en el puerto " + serverPort);
    }

    public TransactionServer(int port, TransactionQueue transactionQueue, AccountService accountService, JwtGenerator jwtGenerator) {
        this.port = port;
        this.transactionQueue = transactionQueue;
        this.accountService = accountService;
        this.jwtGenerator = jwtGenerator;

    }

    public void startServer() {
        try {
            this.server = HttpServer.create(new InetSocketAddress(port), 0);
        } catch (IOException e) {
            e.printStackTrace();
            return;
        }

        HttpContext statusContext       = server.createContext(STATUS_ENDPOINT);
        HttpContext transactionsContext = server.createContext(TRANSACTIONS_ENDPOINT);

        statusContext.setHandler(this::handleStatusRequest);
        transactionsContext.setHandler(this::handleTransactionsRequest);

        WebConfig.apply(statusContext, statusContext, transactionsContext);

        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
    }

    // ---------- Handlers ----------
    private void handleStatusRequest(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.close();
            return;
        }

        String ip = "Unknown";
        try {
            ip = exchange.getLocalAddress().getAddress().getHostAddress();
        } catch (Exception ignore) {}

        double cpuPercent = 0.0;
        try {
            java.lang.management.OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
            if (osBean instanceof com.sun.management.OperatingSystemMXBean) {
                double cpu = ((com.sun.management.OperatingSystemMXBean) osBean).getCpuLoad();
                if (cpu < 0) cpu = 0;            // a veces devuelve -1 si no hay dato
                cpuPercent = cpu * 100.0;
                if (cpuPercent > 100) cpuPercent = 100;
            }
        } catch (Exception ignore) {}

        String json = String.format(
            "{\"status\":\"OK\",\"service\":\"TransactionService\",\"ip\":\"%s\",\"cpu\":%.2f}",
            ip, cpuPercent
        );

        HttpResponseUtils.sendOkJson(json, exchange);
    }

    private void handleTransactionsRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path   = exchange.getRequestURI().getPath(); // /transactions/deposit, etc.
        String[] parts = path.split("/");

        if (!"POST".equalsIgnoreCase(method)) {
            HttpResponseUtils.sendBadRequest("Método no soportado", exchange);
            return;
        }

        if (parts.length < 3) {
            HttpResponseUtils.sendBadRequest("Ruta esperada: /transactions/{accion}", exchange);
            return;
        }

        String curp = authorize(exchange);
        if (curp == null) {
            return; // ya mandó 401
        }

        String action = parts[2].toLowerCase();
        String body = readRequestBody(exchange.getRequestBody());

        try {
            switch (action) {
                case "deposit" -> handleDeposit(curp, body, exchange);
                case "withdraw" -> handleWithdraw(curp, body, exchange);
                case "transfer" -> handleTransfer(curp, body, exchange);
                default -> HttpResponseUtils.sendNotFound(
                        "Acción no soportada: " + action, exchange);
            }
        } catch (IllegalArgumentException e) {
            HttpResponseUtils.sendBadRequest(e.getMessage(), exchange);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            HttpResponseUtils.sendServerError(
                    "Error interno al publicar la transacción", exchange);
        }
    }

    private void handleDeposit(String curp, String body, HttpExchange exchange)
            throws IOException, InterruptedException {

        DepositWithdrawRequest request =
                JsonUtils.fromJson(body, DepositWithdrawRequest.class);

        if (request == null || request.accountId == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido o incompleto", exchange);
            return;
        }

        long amountInCents = pesosToCents(request.amountPesos);
        if (amountInCents <= 0) {
            HttpResponseUtils.sendBadRequest("El monto debe ser positivo", exchange);
            return;
        }

        Account account = accountService.getAccount(request.accountId);
        if (!account.getOwnerCurp().equals(curp)) {
            HttpResponseUtils.sendForbidden("No puedes operar esta cuenta", exchange);
            return;
        }

        Transaction tx = new Transaction(
                UUID.randomUUID().toString(),
                Transaction.Type.DEPOSIT,
                null,
                request.accountId,
                amountInCents,
                System.currentTimeMillis()
        );

        transactionQueue.publish(tx);

        TransactionResponse response = new TransactionResponse();
        response.transactionId = tx.getId();
        response.status = "QUEUED";

        String json = JsonUtils.toJson(response);
        HttpResponseUtils.sendOkJson(json, exchange);
    }

    private void handleWithdraw(String curp, String body, HttpExchange exchange)
            throws IOException, InterruptedException {

        DepositWithdrawRequest request =
                JsonUtils.fromJson(body, DepositWithdrawRequest.class);

        if (request == null || request.accountId == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido o incompleto", exchange);
            return;
        }

        long amountInCents = pesosToCents(request.amountPesos);
        if (amountInCents <= 0) {
            HttpResponseUtils.sendBadRequest("El monto debe ser positivo", exchange);
            return;
        }

        Account account = accountService.getAccount(request.accountId);
        if (!account.getOwnerCurp().equals(curp)) {
            HttpResponseUtils.sendForbidden("No puedes operar esta cuenta", exchange);
            return;
        }

        Transaction tx = new Transaction(
                UUID.randomUUID().toString(),
                Transaction.Type.WITHDRAW,
                request.accountId,
                null,
                amountInCents,
                System.currentTimeMillis()
        );

        transactionQueue.publish(tx);

        TransactionResponse response = new TransactionResponse();
        response.transactionId = tx.getId();
        response.status = "QUEUED";

        String json = JsonUtils.toJson(response);
        HttpResponseUtils.sendOkJson(json, exchange);
    }

    private void handleTransfer(String curp, String body, HttpExchange exchange)
            throws IOException, InterruptedException {

        TransferRequest request =
                JsonUtils.fromJson(body, TransferRequest.class);

        if (request == null ||
                request.fromAccountId == null ||
                request.toAccountId == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido o incompleto", exchange);
            return;
        }

        long amountInCents = pesosToCents(request.amountPesos);
        if (amountInCents <= 0) {
            HttpResponseUtils.sendBadRequest("El monto debe ser positivo", exchange);
            return;
        }

        Account from = accountService.getAccount(request.fromAccountId);
        if (!from.getOwnerCurp().equals(curp)) {
            HttpResponseUtils.sendForbidden(
                    "No puedes transferir desde una cuenta que no es tuya", exchange);
            return;
        }

        // Permitimos que la cuenta destino sea de otro usuario (envío a terceros)
        accountService.getAccount(request.toAccountId); // solo valida existencia

        Transaction tx = new Transaction(
                UUID.randomUUID().toString(),
                Transaction.Type.TRANSFER,
                request.fromAccountId,
                request.toAccountId,
                amountInCents,
                System.currentTimeMillis()
        );

        transactionQueue.publish(tx);

        TransactionResponse response = new TransactionResponse();
        response.transactionId = tx.getId();
        response.status = "QUEUED";

        String json = JsonUtils.toJson(response);
        HttpResponseUtils.sendOkJson(json, exchange);
    }

    // ---------- Autorización (JWT) ----------

    private String authorize(HttpExchange exchange) throws IOException {
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            HttpResponseUtils.sendUnauthorized("Falta header Authorization", exchange);
            return null;
        }

        String token = authHeader.substring("Bearer ".length()).trim();

        if (!jwtGenerator.isValid(token)) {
            HttpResponseUtils.sendUnauthorized("Token inválido o expirado", exchange);
            return null;
        }

        String curp = jwtGenerator.getCurpFromToken(token);
        if (curp == null) {
            HttpResponseUtils.sendUnauthorized("Token sin subject", exchange);
            return null;
        }

        return curp;
    }

    // ---------- Utilidades ----------

    private String readRequestBody(InputStream inputStream) throws IOException {
        byte[] bytes = inputStream.readAllBytes();
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private long pesosToCents(double pesos) {
        return Math.round(pesos * 100.0);
    }

    // ==== DTOs internos ====

    private static class DepositWithdrawRequest {
        public String accountId;
        public double amountPesos;
    }

    private static class TransferRequest {
        public String fromAccountId;
        public String toAccountId;
        public double amountPesos;
    }

    private static class TransactionResponse {
        public String transactionId;
        public String status;
    }
}
