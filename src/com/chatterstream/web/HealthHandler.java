package com.chatterstream.web;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Deployment health check.
 *
 * <p>Returns exactly {@code OK} with HTTP 200 and does not create a session or
 * touch persisted data, so it is safe for container probes.</p>
 */
public final class HealthHandler {

    /**
     * Writes the health response.
     *
     * @param exchange current exchange
     * @throws IOException on write failure
     */
    public void handle(HttpExchange exchange) throws IOException {
        byte[] body = "OK".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }
}
