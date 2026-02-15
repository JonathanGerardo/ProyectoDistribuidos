package com.ipn.escom.fintech.simulador;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.ipn.escom.fintech.common.http.JsonUtils;

public class ClientSimulator {

    private static final String AUTH_BASE_URL        = "http://136.113.242.249:8081";
    private static final String TRANSACTION_BASE_URL = "http://35.208.57.14:80";

    private static final String USER1_CURP     = "CURPTEST0001";
    private static final String USER1_PASSWORD = "1234";
    private static final String USER1_ACCOUNT  = "ACC-CURPTEST0001";

    private static final String USER2_CURP     = "CURPTEST0002";
    private static final String USER2_PASSWORD = "abcd";
    private static final String USER2_ACCOUNT  = "ACC-CURPTEST0002";

    private final int clientCount;
    private final int operationsPerClient;

    public static void main(String[] args) {
        int clients = 5;
        int ops = 20;

        if (args.length >= 1) {
            clients = Integer.parseInt(args[0]);
        }
        if (args.length >= 2) {
            ops = Integer.parseInt(args[1]);
        }

        ClientSimulator simulator = new ClientSimulator(clients, ops);
        simulator.runSimulation();
    }

    public ClientSimulator(int clientCount, int operationsPerClient) {
        this.clientCount = clientCount;
        this.operationsPerClient = operationsPerClient;
    }

    public void runSimulation() {
        System.out.printf("Iniciando simulación con %d clientes, %d operaciones cada uno...%n",
                clientCount, operationsPerClient);

        ExecutorService executor = Executors.newFixedThreadPool(clientCount);

        for (int i = 0; i < clientCount; i++) {
            int clientId = i + 1;
            executor.submit(new ClientTask(clientId, operationsPerClient));
        }

        executor.shutdown();
        while (!executor.isTerminated()) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }

        System.out.println("Simulación terminada.");
    }

    // ----------------------- Tarea de cada cliente -----------------------

    private static class ClientTask implements Runnable {

        private final int clientId;
        private final int operations;
        private final Random random = new Random();

        ClientTask(int clientId, int operations) {
            this.clientId = clientId;
            this.operations = operations;
        }

        @Override
        public void run() {
            try {
                // Elegimos usuario al azar
                boolean useUser1 = random.nextBoolean();
                String curp     = useUser1 ? USER1_CURP     : USER2_CURP;
                String password = useUser1 ? USER1_PASSWORD : USER2_PASSWORD;
                String account  = useUser1 ? USER1_ACCOUNT  : USER2_ACCOUNT;

                String jwt = login(curp, password);
                if (jwt == null) {
                    System.err.printf("[Cliente %d] No se pudo hacer login para %s%n", clientId, curp);
                    return;
                }

                System.out.printf("[Cliente %d] Login OK como %s%n", clientId, curp);

                for (int i = 0; i < operations; i++) {
                    int op = random.nextInt(2); // 0 = depósito, 1 = retiro
                    double amount = 10 + random.nextInt(90); // 10..99 pesos

                    if (op == 0) {
                        doDeposit(account, amount, jwt);
                    } else {
                        doWithdraw(account, amount, jwt);
                    }

                    Thread.sleep(200 + random.nextInt(800)); // entre 200 y 1000 ms
                }

            } catch (Exception e) {
                System.err.printf("[Cliente %d] Error en simulación: %s%n", clientId, e.getMessage());
                e.printStackTrace();
            }
        }

        private String login(String curp, String password) throws IOException {
            String url = AUTH_BASE_URL + "/login";
            String body = String.format(java.util.Locale.US,"{\"curp\":\"%s\",\"password\":\"%s\"}", curp, password);

            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(2000);
            conn.setReadTimeout(2000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }

            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            String resp = readAll(is);
            LoginResponse lr = JsonUtils.fromJson(resp, LoginResponse.class);
            return (lr != null) ? lr.jwt : null;
        }

        private void doDeposit(String accountId, double amountPesos, String jwt) throws IOException {
            String url = TRANSACTION_BASE_URL + "/transactions/deposit";
            String body = String.format(Locale.US,
                    "{\"accountId\":\"%s\",\"amountPesos\":%.2f}", accountId, amountPesos);

            String resp = postJson(url, body, jwt);
            System.out.printf("[Cliente %d] DEPOSIT %.2f -> %s : %s%n",
                    clientId, amountPesos, accountId, resp);
        }

        private void doWithdraw(String accountId, double amountPesos, String jwt) throws IOException {
            String url = TRANSACTION_BASE_URL + "/transactions/withdraw";
            String body = String.format(Locale.US,
                    "{\"accountId\":\"%s\",\"amountPesos\":%.2f}", accountId, amountPesos);

            String resp = postJson(url, body, jwt);
            System.out.printf("[Cliente %d] WITHDRAW %.2f <- %s : %s%n",
                    clientId, amountPesos, accountId, resp);
        }

        private String postJson(String url, String jsonBody, String jwt) throws IOException {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + jwt);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }

            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();

            return "[" + code + "] " + readAll(is);
        }

        private static String readAll(InputStream is) throws IOException {
            if (is == null) return "";
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(is, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                return sb.toString();
            }
        }
    }

    // DTO para respuesta de /login
    private static class LoginResponse {
        public String jwt;
    }
}
