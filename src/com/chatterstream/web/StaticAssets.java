package com.chatterstream.web;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Fixed whitelist for the few static files the application ships.
 *
 * <p>Only exact, known paths are mapped. The request path is never joined to
 * the asset directory directly, so {@code ..} and encoded traversal attempts can
 * never escape it.</p>
 */
public final class StaticAssets {

    /** Public URL of the login/register background. */
    public static final String LOGIN_BACKGROUND = "/static/login-bg.png";
    /** Compatibility alias for the background asset. */
    public static final String BACKGROUND_ALIAS = "/static/background.png";

    private final Path assetsDirectory;

    /**
     * Creates the whitelist.
     *
     * @param assetsDirectory directory containing {@code login-bg.png}
     */
    public StaticAssets(Path assetsDirectory) {
        this.assetsDirectory = assetsDirectory.toAbsolutePath();
    }

    public Path assetsDirectory() {
        return assetsDirectory;
    }

    /**
     * Resolves a public static path to a file, without checking existence.
     *
     * @param requestPath normalised request path
     * @return file path, or {@code null} when the path is not whitelisted
     */
    public Path resolve(String requestPath) {
        if (requestPath == null) {
            return null;
        }
        if (!LOGIN_BACKGROUND.equals(requestPath) && !BACKGROUND_ALIAS.equals(requestPath)) {
            return null;
        }
        Path preferred = assetsDirectory.resolve("login-bg.png");
        if (Files.isRegularFile(preferred)) {
            return preferred;
        }
        Path alias = assetsDirectory.resolve("background.png");
        if (Files.isRegularFile(alias)) {
            return alias;
        }
        return preferred;
    }
}
