package com.chatterstream.media;

import java.util.Optional;

/**
 * Parser for a single HTTP {@code Range} request.
 *
 * <p>Supports the three byte-range forms used by HTML5 video players:
 * {@code bytes=start-end}, {@code bytes=start-} and {@code bytes=-suffix}.
 * Multiple ranges and malformed values return an empty optional so the caller
 * can send {@code 416 Range Not Satisfiable}.</p>
 */
public final class ByteRange {

    private final long start;
    private final long end;

    private ByteRange(long start, long end) {
        this.start = start;
        this.end = end;
    }

    /**
     * Parses a Range header against a known resource length.
     *
     * @param header raw header, may be {@code null}
     * @param length total resource length
     * @return parsed range, or empty when absent/invalid/unsatisfiable
     */
    public static Optional<ByteRange> parse(String header, long length) {
        if (header == null || length <= 0L) {
            return Optional.empty();
        }
        String value = header.trim();
        if (!value.regionMatches(true, 0, "bytes=", 0, 6)) {
            return Optional.empty();
        }
        String spec = value.substring(6).trim();
        if (spec.isEmpty() || spec.indexOf(',') >= 0) {
            return Optional.empty();
        }
        int dash = spec.indexOf('-');
        if (dash < 0) {
            return Optional.empty();
        }
        String rawStart = spec.substring(0, dash).trim();
        String rawEnd = spec.substring(dash + 1).trim();
        long start;
        long end;
        try {
            if (rawStart.isEmpty()) {
                if (rawEnd.isEmpty()) {
                    return Optional.empty();
                }
                long suffix = parseLong(rawEnd);
                if (suffix <= 0L) {
                    return Optional.empty();
                }
                start = Math.max(0L, length - suffix);
                end = length - 1L;
            } else {
                start = parseLong(rawStart);
                if (start < 0L || start >= length) {
                    return Optional.empty();
                }
                end = rawEnd.isEmpty() ? length - 1L : parseLong(rawEnd);
                if (end < start) {
                    return Optional.empty();
                }
                end = Math.min(end, length - 1L);
            }
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        return Optional.of(new ByteRange(start, end));
    }

    private static long parseLong(String value) {
        if (value.length() > 19) {
            throw new NumberFormatException("too long");
        }
        return Long.parseLong(value);
    }

    public long start() {
        return start;
    }

    public long end() {
        return end;
    }

    /**
     * Number of bytes in the selected range.
     *
     * @return length
     */
    public long length() {
        return end - start + 1L;
    }
}
