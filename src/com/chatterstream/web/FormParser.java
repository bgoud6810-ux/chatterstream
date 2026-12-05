package com.chatterstream.web;

import com.chatterstream.exception.ValidationException;
import com.sun.net.httpserver.HttpExchange;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Parses {@code application/x-www-form-urlencoded} bodies and query strings.
 *
 * <p>Bodies are capped at 1 MiB to avoid memory exhaustion. Malformed percent
 * escapes are rejected with a validation error instead of leaking an exception
 * page. Decoding is always UTF-8.</p>
 */
public final class FormParser {

    private static final int MAX_BODY_BYTES = 1_048_576;

    private FormParser() {
        // utility class
    }

    /**
     * Parses a raw query string.
     *
     * @param rawQuery value after {@code ?}, may be {@code null}
     * @return ordered parameter map
     */
    public static Map<String, String> parseQuery(String rawQuery) {
        return parse(rawQuery);
    }

    /**
     * Reads and parses a POST body.
     *
     * @param exchange current exchange
     * @return ordered parameter map
     * @throws IOException when the body cannot be read
     */
    public static Map<String, String> parseBody(HttpExchange exchange) throws IOException {
        try (InputStream input = exchange.getRequestBody();
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(chunk)) != -1) {
                total += read;
                if (total > MAX_BODY_BYTES) {
                    throw new ValidationException("Request body is too large.");
                }
                buffer.write(chunk, 0, read);
            }
            return parse(buffer.toString(StandardCharsets.UTF_8.name()));
        }
    }

    /**
     * Parses an already-read URL-encoded string. Visible for tests.
     *
     * @param encoded encoded parameters
     * @return ordered map
     */
    public static Map<String, String> parse(String encoded) {
        Map<String, String> values = new LinkedHashMap<>();
        if (encoded == null || encoded.isEmpty()) {
            return values;
        }
        for (String pair : encoded.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int equals = pair.indexOf('=');
            String key = equals >= 0 ? pair.substring(0, equals) : pair;
            String value = equals >= 0 ? pair.substring(equals + 1) : "";
            try {
                String decodedKey = URLDecoder.decode(key, StandardCharsets.UTF_8.name());
                String decodedValue = URLDecoder.decode(value, StandardCharsets.UTF_8.name());
                if (!decodedKey.isEmpty()) {
                    values.put(decodedKey, decodedValue);
                }
            } catch (IllegalArgumentException | IOException e) {
                throw new ValidationException("Malformed form data.");
            }
        }
        return values;
    }
}
