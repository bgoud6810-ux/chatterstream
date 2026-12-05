package com.chatterstream.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Synchroniser-token CSRF protection.
 *
 * <p>Every session owns a random CSRF token. Every POST form embeds it in a
 * hidden {@code _csrf} field and the router compares it with
 * {@link MessageDigest#isEqual(byte[], byte[])} to avoid timing leaks. A
 * missing or invalid token produces HTTP 403 before any handler runs.</p>
 */
public final class CsrfProtection {

    /** Hidden form field name. */
    public static final String FIELD = "_csrf";

    private CsrfProtection() {
        // utility class
    }

    /**
     * Constant-time comparison of a submitted token with the session token.
     *
     * @param session current session
     * @param submitted token from the form
     * @return true when valid
     */
    public static boolean isValid(SessionManager.Session session, String submitted) {
        if (session == null || submitted == null || submitted.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                session.csrfToken().getBytes(StandardCharsets.UTF_8),
                submitted.getBytes(StandardCharsets.UTF_8));
    }
}
