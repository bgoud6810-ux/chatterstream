package com.chatterstream.web;

import com.chatterstream.model.User;
import com.chatterstream.service.AppServices;
import com.chatterstream.util.HtmlEscaper;
import com.chatterstream.util.Validator;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Per-request state passed to handlers.
 *
 * <p>Encapsulates the exchange, parsed query/form data, session, current user
 * and service container. Handlers use the convenience methods for CSRF fields,
 * safe redirects and responses instead of touching {@link HttpExchange}
 * directly.</p>
 */
public final class RequestContext {

    private final HttpExchange exchange;
    private final SessionManager.Session session;
    private final Map<String, String> query;
    private final Map<String, String> form;
    private final String path;
    private final String rawQuery;
    private final AppServices services;
    private final User currentUser;
    private final List<MultipartParser.Upload> uploads;

    /**
     * Creates a request context without file uploads.
     *
     * @param exchange HTTP exchange
     * @param session session
     * @param query parsed query parameters
     * @param form parsed form parameters
     * @param path normalised path
     * @param rawQuery encoded query or {@code null}
     * @param services services
     * @param currentUser logged-in user or {@code null}
     */
    public RequestContext(HttpExchange exchange, SessionManager.Session session,
                          Map<String, String> query, Map<String, String> form,
                          String path, String rawQuery, AppServices services,
                          User currentUser) {
        this(exchange, session, query, form, path, rawQuery, services, currentUser, List.of());
    }

    /**
     * Creates a request context.
     *
     * @param exchange HTTP exchange
     * @param session session
     * @param query parsed query parameters
     * @param form parsed form parameters
     * @param path normalised path
     * @param rawQuery encoded query or {@code null}
     * @param services services
     * @param currentUser logged-in user or {@code null}
     * @param uploads uploaded file parts
     */
    public RequestContext(HttpExchange exchange, SessionManager.Session session,
                          Map<String, String> query, Map<String, String> form,
                          String path, String rawQuery, AppServices services,
                          User currentUser, List<MultipartParser.Upload> uploads) {
        this.exchange = exchange;
        this.session = session;
        this.query = query;
        this.form = form;
        this.path = path;
        this.rawQuery = rawQuery;
        this.services = services;
        this.currentUser = currentUser;
        this.uploads = uploads == null ? List.of() : List.copyOf(uploads);
    }

    public HttpExchange exchange() {
        return exchange;
    }

    public SessionManager.Session session() {
        return session;
    }

    public Map<String, String> form() {
        return form;
    }

    public Map<String, String> query() {
        return query;
    }

    /**
     * Returns uploaded file parts.
     *
     * @return uploads, never {@code null}
     */
    public List<MultipartParser.Upload> uploads() {
        return uploads;
    }

    /**
     * Returns uploaded parts for one form field.
     *
     * @param name field name
     * @return matching uploads
     */
    public List<MultipartParser.Upload> uploads(String name) {
        List<MultipartParser.Upload> matching = new ArrayList<>();
        for (MultipartParser.Upload upload : uploads) {
            if (upload.field().equals(name)) {
                matching.add(upload);
            }
        }
        return matching;
    }

    public String path() {
        return path;
    }

    public AppServices services() {
        return services;
    }

    public User currentUser() {
        return currentUser;
    }

    public boolean isLoggedIn() {
        return currentUser != null;
    }

    /**
     * Returns a form parameter, or an empty string.
     *
     * @param name field name
     * @return value
     */
    public String form(String name) {
        return form.getOrDefault(name, "");
    }

    /**
     * Returns a query parameter, or an empty string.
     *
     * @param name parameter name
     * @return value
     */
    public String query(String name) {
        return query.getOrDefault(name, "");
    }

    /**
     * Looks in the form first, then the query string.
     *
     * @param name parameter name
     * @return value or empty string
     */
    public String param(String name) {
        return form.containsKey(name) ? form.get(name) : query(name);
    }

    /**
     * Parses the one-based page parameter, clamped to a sane range.
     *
     * @return page number, at least one
     */
    public int page() {
        String raw = query("page");
        try {
            return Math.max(1, Math.min(100_000, Integer.parseInt(raw)));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /**
     * Builds the hidden CSRF field required by every POST form.
     *
     * @return HTML input element
     */
    public String csrfField() {
        return "<input type=\"hidden\" name=\"" + CsrfProtection.FIELD + "\" value=\""
                + HtmlEscaper.escapeAttribute(session.csrfToken()) + "\">";
    }

    /**
     * Returns the current path plus query, suitable for a validated return link.
     *
     * @return relative request path
     */
    public String returnPath() {
        return rawQuery == null || rawQuery.isEmpty() ? path : path + "?" + rawQuery;
    }

    /**
     * Returns flash data and clears it.
     *
     * @return flash or {@code null}
     */
    public SessionManager.Flash consumeFlash() {
        return session.consumeFlash();
    }

    /**
     * Sends an HTML response.
     *
     * @param status HTTP status
     * @param html document
     * @throws IOException on write failure
     */
    public void html(int status, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    /**
     * Sends a plain text response.
     *
     * @param status HTTP status
     * @param text body
     * @throws IOException on write failure
     */
    public void text(int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    /**
     * Sends a 303 redirect after validating that the target is a relative path.
     *
     * @param target desired location
     * @throws IOException on write failure
     */
    public void redirect(String target) throws IOException {
        String safe = Validator.safeRedirect(target, "/");
        exchange.getResponseHeaders().set("Location", safe);
        exchange.sendResponseHeaders(303, -1);
        exchange.close();
    }

    /**
     * Sends an empty response (used for favicon requests).
     *
     * @param status HTTP status
     * @throws IOException on write failure
     */
    public void empty(int status) throws IOException {
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    /**
     * Splits the path into non-empty segments.
     *
     * @return path segments
     */
    public List<String> segments() {
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (!part.isEmpty()) {
                parts.add(part);
            }
        }
        return parts;
    }
}
