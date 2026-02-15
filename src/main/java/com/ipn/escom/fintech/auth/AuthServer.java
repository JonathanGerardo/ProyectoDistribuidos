package com.ipn.escom.fintech.auth;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

import com.ipn.escom.fintech.common.http.HttpResponseUtils;
import com.ipn.escom.fintech.common.http.JsonUtils;
import com.ipn.escom.fintech.common.web.WebConfig;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.lang.management.ManagementFactory;


/*A qui falta poner el de registrar y que regrese el token al registrarse */
public class AuthServer {

    private static final String STATUS_ENDPOINT = "/status";
    private static final String LOGIN_ENDPOINT  = "/login";
    private static final String REGISTER_ENDPOINT = "/register";

    private final int port;
    private HttpServer server;
    private final AuthService authService;

    public static void main(String[] args) {
        int serverPort = 8081; // Ej: AuthService en 8081
        if (args.length == 1) {
            serverPort = Integer.parseInt(args[0]);
        }

        // Dependencias simples
        long ttlMillis = 60 * 60 * 1000L;
        UserRepository userRepository = new CloudSqlUserRepository();

        JwtGenerator jwtGenerator = new JwtGenerator("a96c93fc1270fa5ec4a093d81eec50eef29f", ttlMillis);//Si lo prefieren cambiar la Secret Key
        AuthService authService = new AuthService(userRepository, jwtGenerator);

        AuthServer authServer = new AuthServer(serverPort, authService);
        authServer.startServer();

        System.out.println("AuthServer escuchando en el puerto " + serverPort);
    }

    public AuthServer(int port, AuthService authService) {
        this.port = port;
        this.authService = authService;
    }

    public void startServer() {
        try {
            this.server = HttpServer.create(new InetSocketAddress(port), 0);
        } catch (IOException e) {
            e.printStackTrace();
            return;
        }

        HttpContext statusContext = server.createContext(STATUS_ENDPOINT);
        HttpContext loginContext  = server.createContext(LOGIN_ENDPOINT);
        HttpContext registerContext = server.createContext(REGISTER_ENDPOINT);

        statusContext.setHandler(this::handleStatusCheckRequest);
        loginContext.setHandler(this::handleLoginRequest);
        registerContext.setHandler(this::handleRegisterRequest);

        WebConfig.apply(statusContext, loginContext, registerContext);

        // Puedes variar el número de hilos igual que en el ejemplo
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
    }

    private void handleStatusCheckRequest(HttpExchange exchange) throws IOException {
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
                if (cpu < 0) cpu = 0;            // a veces es -1 si no hay dato
                cpuPercent = cpu * 100.0;
                if (cpuPercent > 100) cpuPercent = 100;
            }
        } catch (Exception ignore) {}

        String json = String.format(
            "{\"status\":\"OK\",\"service\":\"AuthService\",\"ip\":\"%s\",\"cpu\":%.2f}",
            ip, cpuPercent
        );

        HttpResponseUtils.sendOkJson(json, exchange);
    }

    private void handleLoginRequest(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.close();
            return;
        }

        // Leer body como JSON
        String body = readRequestBody(exchange.getRequestBody());
        LoginRequest loginRequest = JsonUtils.fromJson(body, LoginRequest.class);

        if (loginRequest == null || loginRequest.curp == null || loginRequest.password == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido o incompleto", exchange);
            return;
        }

        try {
            String jwt = authService.login(loginRequest.curp, loginRequest.password);

            LoginResponse loginResponse = new LoginResponse();
            loginResponse.jwt = jwt;

            String json = JsonUtils.toJson(loginResponse);
            HttpResponseUtils.sendOkJson(json, exchange);

        } catch (AuthException e) {
            HttpResponseUtils.sendUnauthorized(e.getMessage(), exchange);
        }
    }

    private String readRequestBody(InputStream inputStream) throws IOException {
        byte[] bytes = inputStream.readAllBytes();
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void handleRegisterRequest(HttpExchange exchange) throws IOException {
        // Solo permitir POST
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.close();
            return;
        }

        String body = readRequestBody(exchange.getRequestBody());
        RegisterRequest request = JsonUtils.fromJson(body, RegisterRequest.class);

        // Validación básica de JSON
        if (request == null) {
            HttpResponseUtils.sendBadRequest("JSON inválido", exchange);
            return;
        }

        try {
            // Llamamos al servicio (que ya valida vacíos y duplicados)
            String jwt = authService.register(request.curp, request.nombre, request.password);
            
            // Devolvemos el token igual que en el login
            LoginResponse response = new LoginResponse();
            response.jwt = jwt;
            
            String jsonResponse = JsonUtils.toJson(response);
            HttpResponseUtils.sendOkJson(jsonResponse, exchange);

        } catch (AuthException e) {
            // Error 400 Bad Request si faltan datos o usuario duplicado
            HttpResponseUtils.sendBadRequest(e.getMessage(), exchange);
        } catch (Exception e) {
            e.printStackTrace();
            HttpResponseUtils.sendServerError("Error interno del servidor", exchange);
        }
    }
    
    // DTOs internos del endpoint
    public static class LoginRequest {
        public String curp;
        public String password;
    }

    public static class LoginResponse {
        public String jwt;
    }

    public static class RegisterRequest {
        public String curp;
        public String nombre;
        public String password;
    }
}
