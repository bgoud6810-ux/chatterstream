package com.chatterstream.web;

import com.sun.net.httpserver.HttpExchange;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-memory session store and cookie handling.
 *
 * <p>A session token is 32 random bytes encoded with Base64 URL-safe encoding.
 * The cookie is {@code HttpOnly} and {@code SameSite=Lax}, which blocks script
 * access and most cross-site request forgery. The {@code Secure} attribute is
 * intentionally omitted for localhost HTTP; production deployments behind TLS
 * should add it.</p>
 *
 * <p>Logging in creates a fresh session id (session fixation prevention).
 * Logging out removes the session and expires the cookie.</p>
 */
public final class SessionManager {

    /** Session cookie name. */
    public static final String COOKIE_NAME = "chatter_session";
    private static final int TOKEN_BYTES = 32;
    private static final long SESSION_TTL_MILLIS = 7L * 24L * 60L * 60L * 1000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ConcurrentMap<String, Session> sessions = new ConcurrentHashMap<>();

    /**
     * One visitor session. Anonymous sessions exist too so that the
     * registration and login forms can carry a CSRF token.
     */
    public static final class Session {

        private final String token;
        private final String csrfToken;
        private final long createdAt;
        private volatile String userId;
        private volatile String flashType;
        private volatile String flashMessage;

        private Session() {
            this.token = randomToken();
            this.csrfToken = randomToken();
            this.createdAt = System.currentTimeMillis();
        }

        public String token() {
            return token;
        }

        public String csrfToken() {
            return csrfToken;
        }

        public String userId() {
            return userId;
        }

        void setUserId(String userId) {
            this.userId = userId;
        }

        boolean isExpired() {
            return System.currentTimeMillis() - createdAt > SESSION_TTL_MILLIS;
        }

        /**
         * Queues a flash message for the next rendered page.
         *
         * @param type {@code success} or {@code error}
         * @param message user-facing message
         */
        public void flash(String type, String message) {
            this.flashType = type;
            this.flashMessage = message;
        }

        /**
         * Removes and returns the pending flash message.
         *
         * @return flash or {@code null}
         */
        public synchronized Flash consumeFlash() {
            if (flashMessage == null) {
                return null;
            }
            Flash flash = new Flash(flashType, flashMessage);
            flashType = null;
            flashMessage = null;
            return flash;
        }
    }

    /**
     * A one-shot user notice.
     *
     * @param type {@code success} or {@code error}
     * @param message text
     */
    public record Flash(String type, String message) {
    }

    /**
     * Reads the current session or creates an anonymous one and sets a cookie.
     *
     * @param exchange current exchange
     * @return session, never {@code null}
     */
    public Session getOrCreate(HttpExchange exchange) {
        prune();
        String token = readCookie(exchange, COOKIE_NAME);
        if (token != null) {
            Session existing = sessions.get(token);
            if (existing != null && !existing.isExpired()) {
                return existing;
            }
            sessions.remove(token);
        }
        Session session = new Session();
        sessions.put(session.token(), session);
        writeCookie(exchange, session.token(), (int) (SESSION_TTL_MILLIS / 1000L));
        return session;
    }

    /**
     * Starts an authenticated session and invalidates the previous token.
     *
     * @param exchange current exchange
     * @param previous existing anonymous session, may be {@code null}
     * @param userId authenticated user id
     * @return fresh authenticated session
     */
    public Session login(HttpExchange exchange, Session previous, String userId) {
        if (previous != null) {
            sessions.remove(previous.token());
        }
        Session session = new Session();
        session.setUserId(userId);
        sessions.put(session.token(), session);
        writeCookie(exchange, session.token(), (int) (SESSION_TTL_MILLIS / 1000L));
        return session;
    }

    /**
     * Destroys a session and expires its cookie.
     *
     * @param exchange current exchange
     * @param session session to destroy
     */
    public void logout(HttpExchange exchange, Session session) {
        if (session != null) {
            sessions.remove(session.token());
        }
        writeCookie(exchange, "", 0);
    }

    /**
     * Returns the live session count, used by documentation diagnostics.
     *
     * @return active sessions
     */
    public int activeSessions() {
        return sessions.size();
    }

    private void prune() {
        sessions.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }

    private static String randomToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String readCookie(HttpExchange exchange, String name) {
        List<String> headers = exchange.getRequestHeaders().get("Cookie");
        if (headers == null) {
            return null;
        }
        for (String header : headers) {
            for (String part : header.split(";")) {
                String trimmed = part.trim();
                int equals = trimmed.indexOf('=');
                if (equals > 0 && trimmed.substring(0, equals).equals(name)) {
                    return trimmed.substring(equals + 1);
                }
            }
        }
        return null;
    }

    private static void writeCookie(HttpExchange exchange, String value, int maxAgeSeconds) {
        String cookie = COOKIE_NAME + "=" + value
                + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAgeSeconds;
        exchange.getResponseHeaders().add("Set-Cookie", cookie);
    }
}
