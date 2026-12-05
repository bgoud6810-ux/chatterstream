package com.chatterstream.web;

import com.chatterstream.exception.AuthException;
import com.chatterstream.exception.ValidationException;
import com.chatterstream.model.User;
import com.chatterstream.service.AppServices;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Front controller for the application.
 *
 * <p>Builds the session, parses query/form data (including streaming multipart
 * uploads), enforces CSRF on every POST, adds security headers, dispatches to a
 * feature handler and renders friendly errors. No stack trace is ever sent to a
 * browser.</p>
 */
public final class Router implements HttpHandler {

    private static final long MAX_MULTIPART_BYTES = 96L * 1024L * 1024L;

    private final AppServices services;
    private final SessionManager sessions;
    private final HtmlRenderer renderer;
    private final HomeHandler homeHandler;
    private final AuthHandler authHandler;
    private final PostHandler postHandler;
    private final ProfileHandler profileHandler;
    private final SearchHandler searchHandler;
    private final TagHandler tagHandler;
    private final NotificationHandler notificationHandler;
    private final DiscoverHandler discoverHandler;
    private final PhotoHandler photoHandler;
    private final MediaHandler mediaHandler;
    private final HealthHandler healthHandler = new HealthHandler();

    /**
     * Creates the router and wires feature handlers.
     *
     * @param services application services
     * @param sessions session manager
     * @param renderer HTML renderer
     */
    public Router(AppServices services, SessionManager sessions, HtmlRenderer renderer) {
        this.services = services;
        this.sessions = sessions;
        this.renderer = renderer;
        this.homeHandler = new HomeHandler(renderer);
        this.authHandler = new AuthHandler(sessions, renderer);
        this.postHandler = new PostHandler(renderer);
        this.profileHandler = new ProfileHandler(renderer);
        this.searchHandler = new SearchHandler(renderer);
        this.tagHandler = new TagHandler(renderer);
        this.notificationHandler = new NotificationHandler(renderer);
        this.discoverHandler = new DiscoverHandler(renderer);
        this.photoHandler = new PhotoHandler(renderer);
        this.mediaHandler = new MediaHandler(renderer, services.mediaStore, services.staticAssets);
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        securityHeaders(exchange);
        String method = exchange.getRequestMethod();
        String path = normalise(exchange.getRequestURI().getPath());

        if ("/health".equals(path)) {
            healthHandler.handle(exchange);
            return;
        }

        try {
            SessionManager.Session session = sessions.getOrCreate(exchange);
            String rawQuery = exchange.getRequestURI().getRawQuery();
            Map<String, String> query;
            Map<String, String> form;
            MultipartParser.Form multipart = null;
            try {
                query = FormParser.parseQuery(rawQuery);
                if ("POST".equals(method)) {
                    if (isMultipart(exchange)) {
                        Path temp = services.mediaStore.newUploadTemp();
                        try {
                            multipart = MultipartParser.parse(exchange, MAX_MULTIPART_BYTES, temp);
                        } catch (IOException | RuntimeException e) {
                            deleteDirectory(temp);
                            throw e;
                        }
                        form = multipart.fields();
                    } else {
                        form = FormParser.parseBody(exchange);
                    }
                } else {
                    form = Map.of();
                }
            } catch (ValidationException e) {
                RequestContext broken = new RequestContext(exchange, session, Map.of(), Map.of(),
                        path, rawQuery, services, null);
                renderError(broken, 400, e.getMessage());
                return;
            }

            User current = null;
            if (session.userId() != null) {
                current = services.auth.findById(session.userId()).orElse(null);
                if (current == null) {
                    session.setUserId(null);
                }
            }
            RequestContext ctx = new RequestContext(exchange, session, query, form, path,
                    rawQuery, services, current,
                    multipart == null ? List.of() : multipart.uploads());

            try {
                if ("POST".equals(method)
                        && !CsrfProtection.isValid(session, form.get(CsrfProtection.FIELD))) {
                    renderError(ctx, 403,
                            "Security check failed. Please refresh the page and try again.");
                    return;
                }

                if ("GET".equals(method) || "POST".equals(method)) {
                    dispatch(ctx, method, path);
                } else {
                    renderError(ctx, 405, "That HTTP method is not supported.");
                }
            } finally {
                if (multipart != null) {
                    multipart.close();
                }
            }
        } catch (ValidationException e) {
            renderErrorSafely(exchange, 400, e.getMessage());
        } catch (AuthException e) {
            renderErrorSafely(exchange, 401, e.getMessage());
        } catch (Exception e) {
            System.err.println("[chatter] Unhandled request error: " + e);
            renderErrorSafely(exchange, 500, "An unexpected error occurred. Please try again.");
        }
    }

    private void dispatch(RequestContext ctx, String method, String path) throws IOException {
        if ("GET".equals(method)) {
            dispatchGet(ctx, path);
        } else {
            dispatchPost(ctx, path);
        }
    }

    private void dispatchGet(RequestContext ctx, String path) throws IOException {
        List<String> segments = ctx.segments();
        switch (path) {
            case "/" -> homeHandler.show(ctx, false);
            case "/following" -> homeHandler.show(ctx, true);
            case "/explore" -> discoverHandler.explore(ctx);
            case "/reels" -> discoverHandler.reels(ctx);
            case "/login" -> authHandler.show(ctx, "login");
            case "/register" -> authHandler.show(ctx, "register");
            case "/logout" -> ctx.redirect("/login");
            case "/search" -> searchHandler.show(ctx);
            case "/notifications" -> notificationHandler.show(ctx);
            case "/favicon.ico" -> ctx.empty(204);
            default -> {
                if (path.startsWith("/static/")) {
                    mediaHandler.serveStatic(ctx, path);
                } else if (segments.size() == 2 && "u".equals(segments.get(0))) {
                    profileHandler.show(ctx, segments.get(1));
                } else if (segments.size() == 3 && "u".equals(segments.get(0))
                        && "videos".equals(segments.get(2))) {
                    profileHandler.showVideos(ctx, segments.get(1));
                } else if (segments.size() == 2 && "post".equals(segments.get(0))) {
                    postHandler.showThread(ctx, segments.get(1));
                } else if (segments.size() == 3 && "post".equals(segments.get(0))
                        && "edit".equals(segments.get(2))) {
                    postHandler.showEdit(ctx, segments.get(1));
                } else if (segments.size() == 2 && "tag".equals(segments.get(0))) {
                    tagHandler.show(ctx, segments.get(1));
                } else if (segments.size() == 2 && "media".equals(segments.get(0))) {
                    mediaHandler.serveVideo(ctx, segments.get(1));
                } else if (segments.size() == 2 && "img".equals(segments.get(0))) {
                    mediaHandler.serveImage(ctx, segments.get(1));
                } else if (segments.size() == 2 && "photo".equals(segments.get(0))) {
                    photoHandler.show(ctx, segments.get(1));
                } else {
                    notFound(ctx);
                }
            }
        }
    }

    private void dispatchPost(RequestContext ctx, String path) throws IOException {
        List<String> segments = ctx.segments();
        switch (path) {
            case "/login" -> authHandler.login(ctx);
            case "/register" -> authHandler.register(ctx);
            case "/logout" -> authHandler.logout(ctx);
            case "/post" -> postHandler.create(ctx);
            case "/notifications/read" -> notificationHandler.markAllRead(ctx);
            default -> {
                if (segments.size() == 3 && "u".equals(segments.get(0))) {
                    String username = segments.get(1);
                    String action = segments.get(2);
                    if ("follow".equals(action)) {
                        profileHandler.follow(ctx, username);
                    } else if ("bio".equals(action)) {
                        profileHandler.updateBio(ctx, username);
                    } else {
                        notFound(ctx);
                    }
                } else if (segments.size() == 3 && "post".equals(segments.get(0))) {
                    String postId = segments.get(1);
                    switch (segments.get(2)) {
                        case "edit" -> postHandler.edit(ctx, postId);
                        case "delete" -> postHandler.delete(ctx, postId);
                        case "like" -> postHandler.like(ctx, postId);
                        case "repost" -> postHandler.repost(ctx, postId);
                        default -> notFound(ctx);
                    }
                } else {
                    notFound(ctx);
                }
            }
        }
    }

    private void notFound(RequestContext ctx) throws IOException {
        ctx.html(404, renderer.error(ctx, 404,
                "The page you asked for does not exist. It may have been deleted."));
    }

    private void renderError(RequestContext ctx, int status, String message) {
        try {
            if (ctx.exchange().getResponseCode() == -1) {
                ctx.html(status, renderer.error(ctx, status, message));
            } else {
                ctx.exchange().close();
            }
        } catch (IOException ignored) {
            ctx.exchange().close();
        }
    }

    private void renderErrorSafely(HttpExchange exchange, int status, String message) {
        try {
            if (exchange.getResponseCode() == -1) {
                SessionManager.Session session = sessions.getOrCreate(exchange);
                RequestContext ctx = new RequestContext(exchange, session, Map.of(), Map.of(),
                        "/", null, services, null);
                ctx.html(status, renderer.error(ctx, status, message));
            } else {
                exchange.close();
            }
        } catch (Exception ignored) {
            exchange.close();
        }
    }

    private static boolean isMultipart(HttpExchange exchange) {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        return contentType != null
                && contentType.toLowerCase(java.util.Locale.ROOT)
                        .startsWith("multipart/form-data");
    }

    private static void deleteDirectory(Path directory) {
        if (directory == null) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // best effort
                }
            });
        } catch (IOException ignored) {
            // best effort
        }
    }

    private static String normalise(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }

    private static void securityHeaders(HttpExchange exchange) {
        var headers = exchange.getResponseHeaders();
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("X-Frame-Options", "DENY");
        headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
        headers.set("Content-Security-Policy",
                "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; "
                        + "base-uri 'none'; frame-ancestors 'none'; img-src 'self' data:; "
                        + "media-src 'self'");
        headers.set("Cache-Control", "no-store");
    }
}
