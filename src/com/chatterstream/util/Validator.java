package com.chatterstream.util;

import com.chatterstream.exception.ValidationException;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Central server-side input validation.
 *
 * <p>Every value that reaches a service passes through this class. The web
 * layer uses the same rules to render helpful messages and to keep redirect
 * targets on-site.</p>
 */
public final class Validator {

    /** Usernames: 3-20 letters, digits or underscores. */
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_]{3,20}$");

    /** Hashtags used in URLs: 1-50 letters, digits or underscores. */
    private static final Pattern TAG = Pattern.compile("^[A-Za-z0-9_]{1,50}$");

    public static final int MAX_POST_LENGTH = 280;
    public static final int MAX_BIO_LENGTH = 160;
    public static final int MIN_PASSWORD_LENGTH = 6;
    public static final int MAX_PASSWORD_LENGTH = 128;
    public static final int MAX_SEARCH_LENGTH = 100;

    private static final Set<String> RESERVED_PATHS = Set.of(
            "/", "/health", "/login", "/register", "/logout", "/post", "/following",
            "/notifications", "/search", "/u", "/tag", "/favicon.ico", "/about");

    private Validator() {
        // utility class
    }

    /**
     * Validates and normalises a username.
     *
     * @param raw raw input
     * @return trimmed username
     * @throws ValidationException when invalid
     */
    public static String requireUsername(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            throw new ValidationException("Username is required.");
        }
        if (!USERNAME.matcher(value).matches()) {
            throw new ValidationException(
                    "Username must be 3-20 characters using letters, numbers or underscore.");
        }
        return value;
    }

    /**
     * Validates a password.
     *
     * @param password raw password (not trimmed; spaces are allowed)
     * @throws ValidationException when too short or too long
     */
    public static void requirePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new ValidationException("Password must be at least "
                    + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            throw new ValidationException("Password must be at most "
                    + MAX_PASSWORD_LENGTH + " characters.");
        }
    }

    /**
     * Validates and trims post content.
     *
     * @param raw raw content
     * @return trimmed content
     * @throws ValidationException when blank or over 280 characters
     */
    public static String requirePostContent(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            throw new ValidationException("A chat cannot be empty.");
        }
        if (value.length() > MAX_POST_LENGTH) {
            throw new ValidationException("A chat cannot be longer than "
                    + MAX_POST_LENGTH + " characters.");
        }
        return value;
    }

    /**
     * Validates and trims a bio.
     *
     * @param raw raw bio, {@code null} becomes empty
     * @return trimmed bio
     * @throws ValidationException when over 160 characters
     */
    public static String sanitizeBio(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() > MAX_BIO_LENGTH) {
            throw new ValidationException("Bio must be at most "
                    + MAX_BIO_LENGTH + " characters.");
        }
        return value;
    }

    /**
     * Validates a search query.
     *
     * @param raw raw query
     * @return trimmed query (may be empty)
     * @throws ValidationException when over 100 characters
     */
    public static String sanitizeSearch(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() > MAX_SEARCH_LENGTH) {
            throw new ValidationException("Search query is too long.");
        }
        return value;
    }

    /**
     * Validates a hashtag path segment.
     *
     * @param tag raw tag
     * @return normalised lower-case tag
     * @throws ValidationException when the tag format is invalid
     */
    public static String requireTag(String tag) {
        String value = tag == null ? "" : tag.trim();
        if (!TAG.matcher(value).matches()) {
            throw new ValidationException("Invalid hashtag.");
        }
        return value.toLowerCase();
    }

    /**
     * Rejects open redirects. Only relative, single-slash paths are accepted.
     *
     * @param target requested redirect target
     * @param fallback safe fallback path
     * @return a safe absolute-path target beginning with a single {@code /}
     */
    public static String safeRedirect(String target, String fallback) {
        if (target == null) {
            return fallback;
        }
        String value = target.trim();
        if (value.isEmpty() || !value.startsWith("/") || value.startsWith("//")
                || value.startsWith("/\\") || value.contains("\\")
                || value.contains("\r") || value.contains("\n")
                || value.contains("://")) {
            return fallback;
        }
        return value;
    }

    /**
     * Returns whether a path is one of the reserved application routes.
     * Profiles with reserved names are still allowed; this is exposed for
     * documentation-oriented checks.
     *
     * @param path path to test
     * @return true when reserved
     */
    public static boolean isReservedPath(String path) {
        return path != null && RESERVED_PATHS.contains(path.toLowerCase());
    }
}
