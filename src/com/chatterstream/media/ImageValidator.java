package com.chatterstream.media;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Content-sniffing for the three image formats the application accepts.
 *
 * <p>File names and browser-supplied content types are ignored: the first
 * bytes of the upload decide the real format. This prevents an HTML or SVG
 * payload from being stored under an image extension.</p>
 */
public final class ImageValidator {

    /** A detected image format. */
    public record ImageKind(String extension, String contentType) {
    }

    private static final ImageKind JPEG = new ImageKind("jpg", "image/jpeg");
    private static final ImageKind PNG = new ImageKind("png", "image/png");
    private static final ImageKind WEBP = new ImageKind("webp", "image/webp");

    private ImageValidator() {
        // utility class
    }

    /**
     * Detects an image format from a file.
     *
     * @param file candidate image
     * @return detected kind, or {@code null} when unsupported
     * @throws IOException on read failure
     */
    public static ImageKind detect(Path file) throws IOException {
        byte[] header = new byte[16];
        int read;
        try (InputStream input = Files.newInputStream(file)) {
            read = input.read(header);
        }
        if (read <= 0) {
            return null;
        }
        return detect(header, read);
    }

    /**
     * Detects an image format from leading bytes.
     *
     * @param header bytes
     * @param length number of valid bytes
     * @return detected kind, or {@code null}
     */
    public static ImageKind detect(byte[] header, int length) {
        if (header == null || length < 4) {
            return null;
        }
        if (length >= 3 && (header[0] & 0xff) == 0xFF && (header[1] & 0xff) == 0xD8
                && (header[2] & 0xff) == 0xFF) {
            return JPEG;
        }
        if (length >= 8 && (header[0] & 0xff) == 0x89 && header[1] == 'P'
                && header[2] == 'N' && header[3] == 'G'
                && (header[4] & 0xff) == 0x0D && (header[5] & 0xff) == 0x0A
                && (header[6] & 0xff) == 0x1A && (header[7] & 0xff) == 0x0A) {
            return PNG;
        }
        if (length >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F'
                && header[3] == 'F' && header[8] == 'W' && header[9] == 'E'
                && header[10] == 'B' && header[11] == 'P') {
            return WEBP;
        }
        return null;
    }

    /**
     * Resolves a stored image id to its file using the known extensions.
     *
     * @param directory image directory
     * @param id safe image id
     * @return file path or {@code null}
     */
    public static Path find(Path directory, String id) {
        for (String extension : new String[]{"jpg", "jpeg", "png", "webp"}) {
            Path candidate = directory.resolve(id + "." + extension);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Returns the MIME type for a stored extension.
     *
     * @param file image file
     * @return MIME type
     */
    public static String contentType(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/jpeg";
    }
}
