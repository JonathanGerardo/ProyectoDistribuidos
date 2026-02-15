package com.ipn.escom.fintech.common.web;

import com.sun.net.httpserver.Filter;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.Set;

public class CorsFilter extends Filter {

    private final Set<String> allowedOrigins;

    public CorsFilter(Set<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void doFilter(HttpExchange exchange, Chain chain) throws IOException {
        String origin = exchange.getRequestHeaders().getFirst("Origin");

        // Agrega headers CORS si viene desde navegador (Origin != null)
        if (origin != null && (allowedOrigins.contains(origin) || allowedOrigins.contains("*"))) {
            Headers rh = exchange.getResponseHeaders();

            // Si quieres permitir credenciales/cookies: NO uses "*", debes “reflejar” el origin
            String allowOriginValue = allowedOrigins.contains("*") ? "*" : origin;

            rh.set("Access-Control-Allow-Origin", allowOriginValue);
            rh.set("Vary", "Origin");
            rh.set("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,OPTIONS");
            rh.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
            rh.set("Access-Control-Max-Age", "3600");
        }

        // Responder preflight
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        chain.doFilter(exchange);
    }

    @Override
    public String description() {
        return "Adds CORS headers and handles preflight OPTIONS";
    }
}
