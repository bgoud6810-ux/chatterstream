package com.chatterstream.util;

/**
 * Escaping rules for the tab-separated persistence format.
 *
 * <p>Backslash, tab, carriage return and line feed are escaped so a record
 * always occupies exactly one physical line. This keeps the file diff-friendly
 * and trivially recoverable after a crash.</p>
 */
public final class Tsv {

    private Tsv() {
        // utility class
    }

    /**
     * Escapes a value for a single TSV field.
     *
     * @param value raw value, {@code null} becomes empty
     * @return escaped value without tabs or newlines
     */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '\t' -> out.append("\\t");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Reverses {@link #escape(String)}.
     *
     * @param value escaped field
     * @return original value
     */
    public static String unescape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        boolean escaped = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (escaped) {
                switch (c) {
                    case 't' -> out.append('\t');
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case '\\' -> out.append('\\');
                    default -> out.append(c);
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else {
                out.append(c);
            }
        }
        if (escaped) {
            out.append('\\');
        }
        return out.toString();
    }
}
