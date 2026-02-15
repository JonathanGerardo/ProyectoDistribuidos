package com.ipn.escom.fintech.audit;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.Executors;

import com.ipn.escom.fintech.auth.JwtGenerator;
import com.ipn.escom.fintech.common.http.HttpResponseUtils;
import com.ipn.escom.fintech.common.http.JsonUtils;
import com.ipn.escom.fintech.common.model.Transaction;
import com.ipn.escom.fintech.common.web.WebConfig;
import com.ipn.escom.fintech.transaction.GcpPubSubTransactionQueue;
import com.ipn.escom.fintech.transaction.TransactionQueue;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.lang.management.ManagementFactory;


public class AuditServer {

    private static final String STATUS_ENDPOINT = "/status";
    private static final String AUDIT_ENDPOINT  = "/audit/transactions";
    private static final String STATS_ENDPOINT = "/audit/stats";


   //Cambiar el ID del proyecto
    private static final String PROJECT_ID = "vibrant-fabric-483522-h9";
    private static final String TOPIC_CONFIRMED = "transacciones-confirmadas";
    private static final String SUB_CONFIRMED   = "transacciones-confirmadas-sub";

    private final int port;
    private HttpServer server;
    private final AuditService auditService;
    private final JwtGenerator jwtGenerator;

    public static void main(String[] args) {
        int serverPort = 8084;
        if (args.length >= 1) {
            serverPort = Integer.parseInt(args[0]);
        }

        // Cola de transacciones confirmadas (simula un tópico Pub/Sub)
        TransactionQueue confirmedQueue = new GcpPubSubTransactionQueue(PROJECT_ID, TOPIC_CONFIRMED, SUB_CONFIRMED);

        AuditService auditService = new AuditService(confirmedQueue);
        auditService.start();


        long ttlMillis = 60 * 60 * 1000L;
        JwtGenerator jwtGenerator = new JwtGenerator("a96c93fc1270fa5ec4a093d81eec50eef29f", ttlMillis);

        AuditServer server = new AuditServer(serverPort, auditService, jwtGenerator);
        server.startServer();

        System.out.println("AuditServer escuchando en el puerto " + serverPort);
    }

    public AuditServer(int port, AuditService auditService, JwtGenerator jwtGenerator) {
        this.port = port;
        this.auditService = auditService;
        this.jwtGenerator = jwtGenerator;
    }

    public void startServer() {
        try {
            this.server = HttpServer.create(new InetSocketAddress(port), 0);
            HttpContext statsContext = server.createContext(STATS_ENDPOINT);
            statsContext.setHandler(this::handleStatsRequest);
        } catch (IOException e) {
            e.printStackTrace();
            return;
        }

        HttpContext statusContext = server.createContext(STATUS_ENDPOINT);
        HttpContext auditContext  = server.createContext(AUDIT_ENDPOINT);

        statusContext.setHandler(this::handleStatusRequest);
        auditContext.setHandler(this::handleTransactionsRequest);

        WebConfig.apply(statusContext, auditContext);

        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
    }

    private void handleStatusRequest(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.close();
            return;
        }

        String ip = "Unknown";
        try {
            // más confiable en server: la IP local del socket
            ip = exchange.getLocalAddress().getAddress().getHostAddress();
        } catch (Exception ignore) {}

        double cpuPercent = 0.0;
        try {
            java.lang.management.OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
            if (osBean instanceof com.sun.management.OperatingSystemMXBean) {
                double cpu = ((com.sun.management.OperatingSystemMXBean) osBean).getCpuLoad();
                if (cpu < 0) cpu = 0;          // a veces regresa -1
                cpuPercent = cpu * 100.0;
                if (cpuPercent > 100) cpuPercent = 100;
            }
        } catch (Exception ignore) {}

        String json = String.format(
            "{\"status\":\"OK\",\"service\":\"AuditService\",\"ip\":\"%s\",\"cpu\":%.2f}",
            ip, cpuPercent
        );

        HttpResponseUtils.sendOkJson(json, exchange);
    }


    private void handleTransactionsRequest(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            HttpResponseUtils.sendBadRequest("Método no soportado", exchange);
            return;
        }

        String curp = authorize(exchange);
        if (curp == null) {
            return; // ya mandó 401
        }

        List<Transaction> log = auditService.getAllTransactions();
        String json = JsonUtils.toJson(log);
        HttpResponseUtils.sendOkJson(json, exchange);
    }

    private void handleStatsRequest(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.close(); return;
        }

        // Opcional: Validar token aquí si quieres seguridad
        // String curp = authorize(exchange); if (curp == null) return;

        List<AuditService.GraphData> stats = auditService.getTransactionStats();
        String json = JsonUtils.toJson(stats);
        HttpResponseUtils.sendOkJson(json, exchange);
    }
    
    //Valida el token; por ahora sólo requiere token válido (cualquier usuario).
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

        return jwtGenerator.getCurpFromToken(token);
    }
}
