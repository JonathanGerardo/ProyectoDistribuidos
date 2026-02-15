package com.ipn.escom.fintech.common.web;

import com.sun.net.httpserver.HttpContext;

import java.util.Set;

public final class WebConfig {

    private WebConfig() {}

    public static void apply(HttpContext... contexts) {
        var cors = new CorsFilter(Set.of(
                "http://localhost:3000",
                "http://127.0.0.1:3000",
                "http://34.110.158.214"
        ));

        for (HttpContext ctx : contexts) {
            ctx.getFilters().add(cors);
        }
    }
}
