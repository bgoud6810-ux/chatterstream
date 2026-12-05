package com.chatterstream.web;

import com.chatterstream.exception.ValidationException;
import com.sun.net.httpserver.HttpExchange;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Streaming {@code multipart/form-data} parser.
 *
 * <p>The request body is never buffered in memory as a whole. Text fields are
 * capped at 1 MiB; file parts are written directly to temporary files inside
 * the application's media directory. The caller validates signatures and sizes
 * before moving a part into permanent storage. A hard body cap protects the
 * server from oversized or malicious requests.</p>
 */
public final class MultipartParser {

    private static final int CHUNK_SIZE = 65_536;
    private static final int PUSHBACK_SIZE = 1_048_576;
    private static final int MAX_LINE_BYTES = 16_384;
    private static final int MAX_FIELD_BYTES = 1_048_576;

    /**
     * One uploaded file part.
     *
     * @param field form field name
     * @param fileName original client-side file name (informational only)
     * @param contentType client-declared content type (not trusted)
     * @param tempFile temporary file on disk
     * @param size number of bytes written
     */
    public record Upload(String field, String fileName, String contentType,
                         Path tempFile, long size) {
    }

    /**
     * Parsed form plus its temporary files.
     */
    public static final class Form implements AutoCloseable {

        private final Map<String, String> fields;
        private final List<Upload> uploads;
        private final Path tempDirectory;

        private Form(Map<String, String> fields, List<Upload> uploads, Path tempDirectory) {
            this.fields = fields;
            this.uploads = uploads;
            this.tempDirectory = tempDirectory;
        }

        public Map<String, String> fields() {
            return fields;
        }

        public List<Upload> uploads() {
            return uploads;
        }

        public List<Upload> uploads(String field) {
            List<Upload> matching = new ArrayList<>();
            for (Upload upload : uploads) {
                if (upload.field().equals(field)) {
                    matching.add(upload);
                }
            }
            return matching;
        }

        @Override
        public void close() {
            for (Upload upload : uploads) {
                try {
                    Files.deleteIfExists(upload.tempFile());
                } catch (IOException ignored) {
                    // best effort
                }
            }
            if (tempDirectory != null) {
                try (var entries = Files.list(tempDirectory)) {
                    for (Path entry : entries.toList()) {
                        Files.deleteIfExists(entry);
                    }
                } catch (IOException ignored) {
                    // best effort
                }
                try {
                    Files.deleteIfExists(tempDirectory);
                } catch (IOException ignored) {
                    // best effort
                }
            }
        }
    }

    private MultipartParser() {
        // utility class
    }

    /**
     * Parses the current request.
     *
     * @param exchange current exchange
     * @param maxBodyBytes hard cap for the entire body
     * @param tempDirectory directory for file parts (created by caller)
     * @return parsed form; close it after the handler has consumed the parts
     * @throws IOException on read failure
     */
    public static Form parse(HttpExchange exchange, long maxBodyBytes, Path tempDirectory)
            throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        String boundary = boundaryOf(contentType);
        if (boundary == null || boundary.isEmpty() || boundary.length() > 200) {
            throw new ValidationException("Malformed multipart request.");
        }
        byte[] delimiter = ("\r\n--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        byte[] firstDelimiter = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
        Map<String, String> fields = new LinkedHashMap<>();
        List<Upload> uploads = new ArrayList<>();
        boolean success = false;
        InputStream counted = new CountingInputStream(exchange.getRequestBody(), maxBodyBytes);
        try (PushbackInputStream input =
                     new PushbackInputStream(new BufferedInputStream(counted, CHUNK_SIZE),
                             PUSHBACK_SIZE)) {
            if (!readFirstBoundary(input, firstDelimiter)) {
                throw new ValidationException("Malformed multipart request.");
            }
            boolean more = true;
            while (more) {
                Map<String, String> headers = readHeaders(input);
                String disposition = headers.getOrDefault("content-disposition", "");
                String name = parameter(disposition, "name");
                if (name == null || name.isBlank()) {
                    throw new ValidationException("Malformed multipart form field.");
                }
                String fileName = parameter(disposition, "filename");
                if (fileName == null) {
                    fileName = parameter(disposition, "filename*");
                }
                String partType = headers.getOrDefault("content-type", "");
                if (fileName != null && !fileName.isBlank()) {
                    Path tempFile = Files.createTempFile(tempDirectory, "part-", ".upload");
                    long size;
                    try (OutputStream output = Files.newOutputStream(tempFile)) {
                        more = readPartBody(input, output, delimiter);
                    } catch (IOException | RuntimeException e) {
                        Files.deleteIfExists(tempFile);
                        throw e;
                    }
                    size = Files.size(tempFile);
                    uploads.add(new Upload(name, safeFileName(fileName), partType, tempFile, size));
                } else {
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    CappedOutputStream capped = new CappedOutputStream(buffer, MAX_FIELD_BYTES);
                    more = readPartBody(input, capped, delimiter);
                    fields.put(name, buffer.toString(StandardCharsets.UTF_8));
                }
            }
            success = true;
        } finally {
            if (!success) {
                for (Upload upload : uploads) {
                    try {
                        Files.deleteIfExists(upload.tempFile());
                    } catch (IOException ignored) {
                        // best effort
                    }
                }
            }
        }
        return new Form(fields, uploads, tempDirectory);
    }

    private static boolean readFirstBoundary(PushbackInputStream input, byte[] first)
            throws IOException {
        for (int lines = 0; lines < 20; lines++) {
            String line = readLine(input);
            if (line == null) {
                return false;
            }
            if (line.equals(new String(first, StandardCharsets.ISO_8859_1))) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, String> readHeaders(PushbackInputStream input) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>();
        while (true) {
            String line = readLine(input);
            if (line == null) {
                throw new ValidationException("Malformed multipart request.");
            }
            if (line.isEmpty()) {
                return headers;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                    line.substring(colon + 1).trim());
        }
    }

    /**
     * Copies one part body to an output stream, stopping at the delimiter.
     *
     * @return true when another part follows, false at the final delimiter
     */
    private static boolean readPartBody(PushbackInputStream input, OutputStream output,
                                        byte[] delimiter) throws IOException {
        byte[] chunk = new byte[CHUNK_SIZE];
        int keep = 0;
        while (true) {
            int read = input.read(chunk, keep, chunk.length - keep);
            if (read < 0) {
                throw new ValidationException("Malformed multipart request.");
            }
            if (read == 0) {
                continue;
            }
            int total = keep + read;
            int index = indexOf(chunk, total, delimiter);
            if (index >= 0) {
                output.write(chunk, 0, index);
                int after = index + delimiter.length;
                if (after < total) {
                    input.unread(chunk, after, total - after);
                }
                int first = input.read();
                int second = input.read();
                if (first == '-' && second == '-') {
                    consumeLineEnd(input);
                    return false;
                }
                if (first == '\r' && second == '\n') {
                    return true;
                }
                throw new ValidationException("Malformed multipart boundary.");
            }
            int write = total - (delimiter.length - 1);
            if (write > 0) {
                output.write(chunk, 0, write);
                keep = total - write;
                System.arraycopy(chunk, write, chunk, 0, keep);
            } else {
                keep = total;
            }
            if (keep >= chunk.length) {
                throw new ValidationException("Malformed multipart request.");
            }
        }
    }

    private static int indexOf(byte[] data, int length, byte[] pattern) {
        outer:
        for (int i = 0; i <= length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static String readLine(PushbackInputStream input) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(128);
        int value;
        while ((value = input.read()) != -1) {
            if (value == '\n') {
                break;
            }
            if (line.size() >= MAX_LINE_BYTES) {
                throw new ValidationException("Multipart header line is too long.");
            }
            line.write(value);
        }
        if (value == -1 && line.size() == 0) {
            return null;
        }
        String text = line.toString(StandardCharsets.ISO_8859_1);
        return text.endsWith("\r") ? text.substring(0, text.length() - 1) : text;
    }

    private static void consumeLineEnd(InputStream input) throws IOException {
        int first = input.read();
        if (first == '\r') {
            input.read();
        }
    }

    private static String boundaryOf(String contentType) {
        if (contentType == null) {
            return null;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        int index = lower.indexOf("boundary=");
        if (index < 0) {
            return null;
        }
        String value = contentType.substring(index + "boundary=".length()).trim();
        int semicolon = value.indexOf(';');
        if (semicolon >= 0) {
            value = value.substring(0, semicolon).trim();
        }
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static String parameter(String header, String name) {
        if (header == null || header.isEmpty()) {
            return null;
        }
        for (String part : header.split(";")) {
            String trimmed = part.trim();
            int equals = trimmed.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String key = trimmed.substring(0, equals).trim().toLowerCase(Locale.ROOT);
            if (!key.equals(name.toLowerCase(Locale.ROOT))) {
                continue;
            }
            String value = trimmed.substring(equals + 1).trim();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = value.substring(1, value.length() - 1);
            }
            return value;
        }
        return null;
    }

    private static String safeFileName(String fileName) {
        String value = fileName.replace('\\', '/');
        int slash = value.lastIndexOf('/');
        if (slash >= 0) {
            value = value.substring(slash + 1);
        }
        return value.length() > 120 ? value.substring(value.length() - 120) : value;
    }

    private static final class CountingInputStream extends FilterInputStream {

        private final long limit;
        private long total;

        private CountingInputStream(InputStream input, long limit) {
            super(input);
            this.limit = limit;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value >= 0) {
                add(1);
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) {
                add(read);
            }
            return read;
        }

        private void add(int count) {
            total += count;
            if (total > limit) {
                throw new ValidationException("Upload is too large.");
            }
        }
    }

    private static final class CappedOutputStream extends OutputStream {

        private final OutputStream delegate;
        private final int limit;
        private int written;

        private CappedOutputStream(OutputStream delegate, int limit) {
            this.delegate = delegate;
            this.limit = limit;
        }

        @Override
        public void write(int value) throws IOException {
            add(1);
            delegate.write(value);
        }

        @Override
        public void write(byte[] buffer, int offset, int length) throws IOException {
            add(length);
            delegate.write(buffer, offset, length);
        }

        private void add(int count) {
            written += count;
            if (written > limit) {
                throw new ValidationException("A form field is too large.");
            }
        }
    }
}
