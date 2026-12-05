package com.chatterstream;

import com.chatterstream.service.AppServices;
import com.chatterstream.service.DemoDataSeeder;
import com.chatterstream.web.HtmlRenderer;
import com.chatterstream.web.Router;
import com.chatterstream.web.SessionManager;
import com.sun.net.httpserver.HttpServer;
import java.awt.Desktop;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Application entry point.
 *
 * <p>Resolves the port from the first argument, then the {@code PORT}
 * environment variable, then 8080; loads data; seeds demo content on the first
 * run; binds the JDK HTTP server to {@code 0.0.0.0}; prints a banner; and tries
 * to open the default browser.</p>
 */
public final class Main {

    private Main() {
        // entry point only
    }

    /**
     * Starts Chatter Stream.
     *
     * @param args optional port number
     */
    public static void main(String[] args) {
        int port = resolvePort(args);
        Path dataDirectory = Paths.get(envOrDefault("CHATTER_DATA_DIR", "data"));
        Path assetsDirectory = Paths.get(envOrDefault("CHATTER_ASSETS_DIR", "assets"));
        Path seedMediaDirectory = Paths.get(envOrDefault("CHATTER_SEED_MEDIA_DIR", "seed-media"));
        AppServices services = AppServices.create(dataDirectory, assetsDirectory, seedMediaDirectory);
        boolean seeded = DemoDataSeeder.seedIfNeeded(services);

        SessionManager sessions = new SessionManager();
        HtmlRenderer renderer = new HtmlRenderer(services);
        Router router = new Router(services, sessions, renderer);

        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        } catch (IOException e) {
            System.err.println("Could not start Chatter Stream on port " + port + ": "
                    + e.getMessage());
            System.err.println("Is another process already using that port?");
            System.exit(1);
            return;
        }
        int workers = Math.max(4, Runtime.getRuntime().availableProcessors() * 2);
        ExecutorService executor = Executors.newFixedThreadPool(workers, runnable -> {
            Thread thread = new Thread(runnable, "chatter-worker");
            thread.setDaemon(false);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/", router);
        server.start();

        printBanner(port);
        if (seeded) {
            System.out.println(" Seeded demo community (v" + DemoDataSeeder.SEED_VERSION
                    + ") in " + services.dataDirectory());
            System.out.println();
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(0);
            executor.shutdownNow();
        }, "chatter-shutdown"));

        openBrowser(port);
    }

    private static int resolvePort(String[] args) {
        String raw = null;
        if (args != null && args.length > 0 && !args[0].isBlank()) {
            raw = args[0].trim();
        } else {
            raw = System.getenv("PORT");
        }
        if (raw == null || raw.isBlank()) {
            return 8080;
        }
        try {
            int port = Integer.parseInt(raw);
            if (port < 1 || port > 65_535) {
                throw new NumberFormatException("out of range");
            }
            return port;
        } catch (NumberFormatException e) {
            System.err.println("Invalid port '" + raw + "'. Use a number between 1 and 65535.");
            System.exit(2);
            return 8080;
        }
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void printBanner(int port) {
        System.out.println("=====================================================");
        System.out.println(" Chatter Stream is running!");
        System.out.println(" Open in browser:  http://localhost:" + port);
        System.out.println(" Network URL:      http://" + lanAddress() + ":" + port);
        System.out.println(" Demo login:       demo / demo123");
        System.out.println("=====================================================");
    }

    private static String lanAddress() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            String fallback = null;
            while (interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()
                            && !address.isLinkLocalAddress()) {
                        if (address.isSiteLocalAddress()) {
                            return address.getHostAddress();
                        }
                        if (fallback == null) {
                            fallback = address.getHostAddress();
                        }
                    }
                }
            }
            if (fallback != null) {
                return fallback;
            }
        } catch (SocketException e) {
            // fall through to localhost
        }
        return "127.0.0.1";
    }

    private static void openBrowser(int port) {
        if ("true".equalsIgnoreCase(System.getenv("CHATTER_NO_BROWSER"))) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create("http://localhost:" + port));
            }
        } catch (Exception e) {
            // Headless containers and servers without a browser are fine.
            System.out.println(" (Could not open a browser automatically; use the URL above.)");
        }
    }
}
