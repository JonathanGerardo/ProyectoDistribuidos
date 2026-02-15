package com.ipn.escom.fintech.common.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class HttpResponseUtils {

    public static void sendOkText(String body, HttpExchange exchange) throws IOException {
        sendResponse(body, "text/plain; charset=UTF-8", 200, exchange);
    }

    public static void sendOkJson(String body, HttpExchange exchange) throws IOException {
        sendResponse(body, "application/json; charset=UTF-8", 200, exchange);
    }

    public static void sendBadRequest(String body, HttpExchange exchange) throws IOException {
        sendResponse(body, "text/plain; charset=UTF-8", 400, exchange);
    }

    public static void sendUnauthorized(String body, HttpExchange exchange) throws IOException {
        sendResponse(body, "text/plain; charset=UTF-8", 401, exchange);
    }

    public static void sendNotFound(String body, HttpExchange exchange) throws IOException {
        sendResponse(body, "text/plain; charset=UTF-8", 404, exchange);
    }

    public static void sendServerError(String body, HttpExchange exchange) throws IOException {
        sendResponse(body, "text/plain; charset=UTF-8", 500, exchange);
    }

    public static void sendForbidden(String body, HttpExchange exchange) throws IOException {
        sendResponse(body, "text/plain; charset=UTF-8", 403, exchange);
    }

    private static void sendResponse(String body,
                                     String contentType,
                                     int statusCode,
                                     HttpExchange exchange) throws IOException {

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.add("Content-Type", contentType);

        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
        exchange.close();
    }
}
