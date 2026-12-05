package com.chatterstream;

import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.service.AppServices;
import com.chatterstream.web.HtmlRenderer;
import com.chatterstream.web.Router;
import com.chatterstream.web.SessionManager;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * End-to-end HTTP tests against a real {@link HttpServer} on an ephemeral port.
 *
 * <p>These tests exercise cookies, CSRF rejection, registration, login,
 * security headers, open-redirect prevention, health checks and XSS-safe
 * rendering.</p>
 */
public final class WebTests {

    private static final Pattern CSRF_PATTERN =
            Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    private WebTests() {
        // suite
    }

    /**
     * Runs HTTP integration tests.
     *
     * @param t runner
     */
    public static void run(TestRunner t) {
        t.test("GET /health returns OK without a session", () -> {
            try (WebServer web = new WebServer()) {
                Response response = web.get("/health");
                t.assertEquals(200, response.status());
                t.assertEquals("OK", response.body());
                t.assertContains(response.header("Content-Type"), "text/plain");
                t.assertTrue("health does not set a cookie", response.cookie() == null);
            }
        });

        t.test("POST without a CSRF token is rejected with 403", () -> {
            try (WebServer web = new WebServer()) {
                Response page = web.get("/register");
                t.assertEquals(200, page.status());
                t.assertTrue("csrf token embedded", csrf(page.body()) != null);
                Response response = web.post("/register", Map.of(
                        "username", "sneaky",
                        "password", "secret1",
                        "confirm", "secret1"), page.cookie());
                t.assertEquals(403, response.status());
                t.assertContains(response.body(), "Security check failed");
                t.assertTrue("user was not created",
                        web.services.auth.findByUsername("sneaky").isEmpty());
            }
        });

        t.test("Registration with a valid CSRF token logs the user in", () -> {
            try (WebServer web = new WebServer()) {
                Response page = web.get("/register");
                String token = csrf(page.body());
                Response response = web.post("/register", Map.of(
                        "username", "webuser",
                        "password", "secret1",
                        "confirm", "secret1",
                        "_csrf", token), page.cookie());
                t.assertEquals(303, response.status());
                t.assertEquals("/", response.header("Location"));
                t.assertTrue("user created",
                        web.services.auth.findByUsername("webuser").isPresent());
                Response home = web.get("/", response.cookie());
                t.assertContains(home.body(), "@webuser");
                t.assertContains(home.body(), "Log out");
            }
        });

        t.test("Login with a valid CSRF token rotates the session", () -> {
            try (WebServer web = new WebServer()) {
                web.services.auth.register("loginuser", "secret1", null);
                Response page = web.get("/login");
                String token = csrf(page.body());
                Response response = web.post("/login", Map.of(
                        "username", "loginuser",
                        "password", "secret1",
                        "_csrf", token), page.cookie());
                t.assertEquals(303, response.status());
                t.assertNotEquals(page.cookie(), response.cookie());
                Response home = web.get("/", response.cookie());
                t.assertContains(home.body(), "@loginuser");
                t.assertContains(home.body(), "Following");
            }
        });

        t.test("Security headers are present and no JavaScript is shipped", () -> {
            try (WebServer web = new WebServer()) {
                Response response = web.get("/");
                t.assertEquals(200, response.status());
                t.assertContains(response.header("Content-Security-Policy"),
                        "default-src 'none'");
                t.assertEquals("DENY", response.header("X-Frame-Options"));
                t.assertEquals("nosniff", response.header("X-Content-Type-Options"));
                t.assertNotContains(response.body(), "<script");
                t.assertContains(response.body(), "<style>");
            }
        });

        t.test("Post markup escapes scripts and still linkifies hashtags", () -> {
            try (WebServer web = new WebServer()) {
                User user = web.services.auth.register("xssuser", "secret1", null);
                web.services.postService.create(user.id(),
                        "<script>alert('xss')</script> #java @alice", null);
                Response response = web.get("/");
                t.assertNotContains(response.body(), "<script>alert");
                t.assertContains(response.body(), "&lt;script&gt;");
                t.assertContains(response.body(), "href=\"/tag/java\"");
                t.assertContains(response.body(), "href=\"/u/alice\"");
            }
        });

        t.test("Follow redirects reject external next targets", () -> {
            try (WebServer web = new WebServer()) {
                web.services.auth.register("alice", "secret1", null);
                web.services.auth.register("follower", "secret1", null);
                Response loginPage = web.get("/login");
                Response login = web.post("/login", Map.of(
                        "username", "follower",
                        "password", "secret1",
                        "_csrf", csrf(loginPage.body())), loginPage.cookie());
                t.assertEquals(303, login.status());
                Response home = web.get("/", login.cookie());
                Response follow = web.post("/u/alice/follow", Map.of(
                        "next", "https://evil.example/steal",
                        "_csrf", csrf(home.body())), login.cookie());
                t.assertEquals(303, follow.status());
                t.assertEquals("/u/alice", follow.header("Location"));
            }
        });

        t.test("An unknown page returns a friendly 404", () -> {
            try (WebServer web = new WebServer()) {
                Response response = web.get("/definitely-not-a-page");
                t.assertEquals(404, response.status());
                t.assertContains(response.body(), "Page not found");
                t.assertContains(response.body(), "Back to home");
            }
        });
    }

    private static String csrf(String html) {
        Matcher matcher = CSRF_PATTERN.matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static final class WebServer implements AutoCloseable {

        private final Path directory;
        private final AppServices services;
        private final HttpServer server;
        private final ExecutorService executor;
        private final HttpClient client;
        private final String base;

        private WebServer() throws IOException {
            directory = Files.createTempDirectory("chatter-web-");
            services = AppServices.create(directory);
            SessionManager sessions = new SessionManager();
            HtmlRenderer renderer = new HtmlRenderer(services);
            Router router = new Router(services, sessions, renderer);
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            executor = Executors.newFixedThreadPool(4);
            server.setExecutor(executor);
            server.createContext("/", router);
            server.start();
            base = "http://127.0.0.1:" + server.getAddress().getPort();
            client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
        }

        private Response get(String path) throws IOException, InterruptedException {
            return get(path, null);
        }

        private Response get(String path, String cookie) throws IOException, InterruptedException {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .timeout(Duration.ofSeconds(10))
                    .GET();
            if (cookie != null) {
                request.header("Cookie", cookie);
            }
            return send(request.build());
        }

        private Response post(String path, Map<String, String> form, String cookie)
                throws IOException, InterruptedException {
            String body = form.entrySet().stream()
                    .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                    .collect(Collectors.joining("&"));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (cookie != null) {
                request.header("Cookie", cookie);
            }
            return send(request.build());
        }

        private Response send(HttpRequest request) throws IOException, InterruptedException {
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Response(response.statusCode(), response.body(), response.headers());
        }

        private static String encode(String value) {
            return URLEncoder.encode(value, StandardCharsets.UTF_8);
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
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
    }

    private record Response(int status, String body,
                            java.net.http.HttpHeaders headers) {

        private String header(String name) {
            Optional<String> value = headers.firstValue(name);
            return value.orElse("");
        }

        private String cookie() {
            List<String> values = headers.allValues("Set-Cookie");
            if (values.isEmpty()) {
                return null;
            }
            String raw = values.get(values.size() - 1);
            int semicolon = raw.indexOf(';');
            return semicolon < 0 ? raw : raw.substring(0, semicolon);
        }
    }
}
