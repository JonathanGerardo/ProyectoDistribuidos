package com.ipn.escom.fintech.account;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.Executors;

import com.ipn.escom.fintech.auth.JwtGenerator;
import com.ipn.escom.fintech.common.http.HttpResponseUtils;
import com.ipn.escom.fintech.common.http.JsonUtils;
import com.ipn.escom.fintech.common.model.Account;
import com.ipn.escom.fintech.common.web.WebConfig;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public class AccountServer {

    private static final String STATUS_ENDPOINT   = "/status";
    private static final String ACCOUNTS_ENDPOINT = "/accounts";
    private static final String TRANSFER_ENDPOINT = "/accounts/transfer";
    private static final String ALL_ACCOUNTS_ENDPOINT = "/accounts/all";

    private final int port;
    private HttpServer server;
    private final AccountService accountService;
    private final JwtGenerator jwtGenerator;

    public static void main(String[] args) {
        int serverPort = 8082;
        if (args.length >= 1) {
            serverPort = Integer.parseInt(args[0]);
        }

        AccountRepository repository = new CloudSqlAccountRepository();
        AccountService accountService = new AccountService(repository);
        long ttlMillis = 60 * 60 * 1000L;

        // MISMA clave que en AuthServer
        JwtGenerator jwtGenerator =
                new JwtGenerator("a96c93fc1270fa5ec4a093d81eec50eef29f", ttlMillis);

        AccountServer accountServer =
                new AccountServer(serverPort, accountService, jwtGenerator);
        accountServer.startServer();

        System.out.println("AccountServer escuchando en el puerto " + serverPort);
    }

    public AccountServer(int port,
                         AccountService accountService,
                         JwtGenerator jwtGenerator) {
        this.port = port;
        this.accountService = accountService;
        this.jwtGenerator = jwtGenerator;
    }

    public void startServer() {
        HttpContext allAccountsContext;
        try {
            this.server = HttpServer.create(new InetSocketAddress(port), 0);
            allAccountsContext = server.createContext(ALL_ACCOUNTS_ENDPOINT);
            allAccountsContext.setHandler(this::handleAllAccountsRequest);
        } catch (IOException e) {
            e.printStackTrace();
            return;
        }

        HttpContext statusContext   = server.createContext(STATUS_ENDPOINT);
        HttpContext accountsContext = server.createContext(ACCOUNTS_ENDPOINT);
        HttpContext transferContext = server.createContext(TRANSFER_ENDPOINT);

        statusContext.setHandler(this::handleStatusRequest);
        accountsContext.setHandler(this::handleAccountsRequest);
        transferContext.setHandler(this::handleTransferRequest);

        WebConfig.apply(statusContext, accountsContext, transferContext, allAccountsContext);

        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();
    }

    // ---------- /status (sin auth) ----------

    private void handleAllAccountsRequest(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponseUtils.sendBadRequest("Método no soportado", exchange);
            return;
        }

        // Validación de Token (Cualquier usuario logueado puede ver esto por ahora)
        String curp = authorize(exchange);
        if (curp == null) return;

        // VERIFICACIÓN DE ADMIN
        if (!"CURPADMIN000".equals(curp)) {
            HttpResponseUtils.sendForbidden("Acceso denegado: Solo el administrador puede ver esto.", exchange);
            return;
        }

        try {
            Collection<Account> accounts = accountService.getAllAccounts();
            
            // Convertimos a un DTO para mostrar Pesos en lugar de centavos
            List<AccountResponse> responseList = new ArrayList<>();
            for (Account acc : accounts) {
                AccountResponse res = new AccountResponse();
                res.accountId = acc.getId();
                res.ownerCurp = acc.getOwnerCurp();
                res.balancePesos = centsToPesos(acc.getBalanceInCents());
                responseList.add(res);
            }

            String json = JsonUtils.toJson(responseList);
            HttpResponseUtils.sendOkJson(json, exchange);
        } catch (Exception e) {
            e.printStackTrace();
            HttpResponseUtils.sendServerError("Error al obtener cuentas", exchange);
        }
    }

    private void handleStatusRequest(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.close();
            return;
        }

        String ip = "Unknown";
        try {
            ip = exchange.getLocalAddress().getAddress().getHostAddress();
        } catch (Exception e) {
            e.printStackTrace();
        }

        double cpuLoad = 0.0;
        try {
            // 1. Obtenemos el Bean estándar
            java.lang.management.OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
            
            // 2. Verificamos si es la versión de Sun/Oracle que tiene el método de CPU
            if (osBean instanceof com.sun.management.OperatingSystemMXBean) {
                // 3. Hacemos el cast explícito usando el nombre completo
                cpuLoad = ((com.sun.management.OperatingSystemMXBean) osBean).getCpuLoad();
                if (cpuLoad < 0) cpuLoad = 0;
                cpuLoad *= 100.0;
            }
        } catch (Exception e) {
            // Si falla (ej. en Mac o Linux sin acceso), se queda en 0.0
        }

        // Construimos el JSON manualmente
        String json = String.format("{\"status\":\"OK\",\"service\":\"AccountService\",\"ip\":\"%s\",\"cpu\":%.2f}", ip, cpuLoad);
        HttpResponseUtils.sendOkJson(json, exchange);
    }

    // ---------- /accounts ----------

    private void handleAccountsRequest(HttpExchange exchange) throws IOException {
        // Ahora authorize devuelve la CURP
        String curp = authorize(exchange);
        if (curp == null) {
            return; // ya mandó 401 adentro
        }

        String method = exchange.getRequestMethod();
        String path   = exchange.getRequestURI().getPath(); // /accounts/ACC-1, etc.
        String[] parts = path.split("/");

        if ("GET".equalsIgnoreCase(method)) {
            // /accounts/{id}
            if (parts.length == 3 && !"".equals(parts[2])) {
                String accountId = parts[2];
                handleGetAccount(curp, accountId, exchange);
            } else {
                HttpResponseUtils.sendBadRequest("Debe especificar /accounts/{id}", exchange);
            }
        } else if ("POST".equalsIgnoreCase(method)) {
            // /accounts/{id}/deposit o /accounts/{id}/withdraw
            if (parts.length == 4) {
                String accountId = parts[2];
                String action    = parts[3];

                if ("deposit".equalsIgnoreCase(action)) {
                    handleDeposit(curp, accountId, exchange);
                } else if ("withdraw".equalsIgnoreCase(action)) {
                    handleWithdraw(curp, accountId, exchange);
                } else {
                    HttpResponseUtils.sendNotFound("Acción no soportada: " + action, exchange);
                }
            } else {
                HttpResponseUtils.sendBadRequest(
                        "Ruta esperada: /accounts/{id}/deposit o /withdraw", exchange);
            }
        } else {
            HttpResponseUtils.sendBadRequest("Método no soportado", exchange);
        }
    }

    // ---------- /accounts/transfer ----------

    private void handleTransferRequest(HttpExchange exchange) throws IOException {
        String curp = authorize(exchange);
        if (curp == null) return;

        String body = readRequestBody(exchange.getRequestBody());
        TransferRequest request = JsonUtils.fromJson(body, TransferRequest.class);

        if (request == null ||
                request.fromAccountId == null ||
                request.toAccountId == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido o incompleto", exchange);
            return;
        }

        long amountInCents = pesosToCents(request.amountPesos);

        try {
            Account from = accountService.getAccount(request.fromAccountId);
            Account to   = accountService.getAccount(request.toAccountId);

            // Ambas cuentas deben ser del mismo usuario (curp del token)
            if (!from.getOwnerCurp().equals(curp) || !to.getOwnerCurp().equals(curp)) {
                HttpResponseUtils.sendForbidden(
                        "No puedes transferir entre cuentas que no son tuyas", exchange);
                return;
            }

            accountService.transfer(request.fromAccountId, request.toAccountId, amountInCents);
            HttpResponseUtils.sendOkText("Transferencia realizada\n", exchange);
        } catch (IllegalArgumentException | IllegalStateException e) {
            HttpResponseUtils.sendBadRequest(e.getMessage(), exchange);
        }
    }

    // ---------- Handlers de operaciones ----------

    private void handleGetAccount(String curp,
                                  String accountId,
                                  HttpExchange exchange) throws IOException {
        try {
            Account account = accountService.getAccount(accountId);

            if (!account.getOwnerCurp().equals(curp)) {
                HttpResponseUtils.sendForbidden("No puedes ver esta cuenta", exchange);
                return;
            }

            AccountResponse response = new AccountResponse();
            response.accountId = account.getId();
            response.ownerCurp = account.getOwnerCurp();
            response.balancePesos = centsToPesos(account.getBalanceInCents());

            String json = JsonUtils.toJson(response);
            HttpResponseUtils.sendOkJson(json, exchange);
        } catch (IllegalArgumentException e) {
            HttpResponseUtils.sendBadRequest(e.getMessage(), exchange);
        }
    }

    private void handleDeposit(String curp,
                               String accountId,
                               HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange.getRequestBody());
        AmountRequest request = JsonUtils.fromJson(body, AmountRequest.class);

        if (request == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido", exchange);
            return;
        }

        long amountInCents = pesosToCents(request.amountPesos);

        try {
            Account account = accountService.getAccount(accountId);

            if (!account.getOwnerCurp().equals(curp)) {
                HttpResponseUtils.sendForbidden("No puedes operar esta cuenta", exchange);
                return;
            }

            account = accountService.deposit(accountId, amountInCents);

            AccountResponse response = new AccountResponse();
            response.accountId = account.getId();
            response.ownerCurp = account.getOwnerCurp();
            response.balancePesos = centsToPesos(account.getBalanceInCents());

            String json = JsonUtils.toJson(response);
            HttpResponseUtils.sendOkJson(json, exchange);
        } catch (IllegalArgumentException | IllegalStateException e) {
            HttpResponseUtils.sendBadRequest(e.getMessage(), exchange);
        }
    }

    private void handleWithdraw(String curp,
                                String accountId,
                                HttpExchange exchange) throws IOException {
        String body = readRequestBody(exchange.getRequestBody());
        AmountRequest request = JsonUtils.fromJson(body, AmountRequest.class);

        if (request == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido", exchange);
            return;
        }

        long amountInCents = pesosToCents(request.amountPesos);

        try {
            Account account = accountService.getAccount(accountId);

            if (!account.getOwnerCurp().equals(curp)) {
                HttpResponseUtils.sendForbidden("No puedes operar esta cuenta", exchange);
                return;
            }

            account = accountService.withdraw(accountId, amountInCents);

            AccountResponse response = new AccountResponse();
            response.accountId = account.getId();
            response.ownerCurp = account.getOwnerCurp();
            response.balancePesos = centsToPesos(account.getBalanceInCents());

            String json = JsonUtils.toJson(response);
            HttpResponseUtils.sendOkJson(json, exchange);
        } catch (IllegalArgumentException | IllegalStateException e) {
            HttpResponseUtils.sendBadRequest(e.getMessage(), exchange);
        }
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

    private double centsToPesos(long cents) {
        return cents / 100.0;
    }

    // ==== DTOs internos del servidor (solo para JSON) ====

    private static class AmountRequest {
        public double amountPesos;
    }

    private static class TransferRequest {
        public String fromAccountId;
        public String toAccountId;
        public double amountPesos;
    }

    private static class AccountResponse {
        public String accountId;
        public String ownerCurp;
        public double balancePesos;
    }
}

