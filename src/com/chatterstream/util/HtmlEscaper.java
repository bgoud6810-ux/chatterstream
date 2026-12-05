package com.chatterstream.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * XSS-safe HTML helpers.
 *
 * <p>The golden rule of this class: <strong>escape first, decorate second</strong>.
 * Raw user text is escaped before any hashtag or mention is turned into a link.
 * Because the decorators only ever wrap already-escaped text and only allow
 * {@code [A-Za-z0-9_]} inside the link, user input can never inject markup.</p>
 */
public final class HtmlEscaper {

    /**
     * Matches either an HTML entity produced by {@link #escape(String)} or a
     * hashtag/mention preceded by a non-word character. Entities are consumed
     * as a whole so the {@code #} inside {@code &#39;} is never mistaken for a
     * hashtag.
     */
    private static final Pattern LINKIFIABLE = Pattern.compile(
            "&(?:#[0-9]+|#[xX][0-9a-fA-F]+|[A-Za-z][A-Za-z0-9]*);"
            + "|(?<![A-Za-z0-9_])[@#]([A-Za-z0-9_]+)");

    private static final int MAX_MENTION_LENGTH = 20;
    private static final int MAX_TAG_LENGTH = 50;

    private HtmlEscaper() {
        // utility class
    }

    /**
     * Escapes the five HTML-sensitive characters.
     *
     * @param value raw text, may be {@code null}
     * @return escaped text, never {@code null}
     */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Escapes a value for use inside a double-quoted HTML attribute.
     *
     * @param value raw value
     * @return escaped value
     */
    public static String escapeAttribute(String value) {
        return escape(value);
    }

    /**
     * Escapes text, then linkifies hashtags and mentions, then converts
     * newlines to {@code <br>} elements.
     *
     * <p>This is the only method that should be used for post bodies.
     * The generated anchors can only contain characters from the
     * {@code [A-Za-z0-9_]} alphabet, so the result is XSS-safe.</p>
     *
     * @param raw raw user content
     * @return safe HTML fragment
     */
    public static String escapeAndLinkify(String raw) {
        String escaped = escape(raw);
        Matcher matcher = LINKIFIABLE.matcher(escaped);
        StringBuilder out = new StringBuilder(escaped.length() + 32);
        while (matcher.find()) {
            String name = matcher.group(1);
            if (name == null) {
                // An escaped entity such as &#39; or &amp;: leave it untouched.
                matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            String sigil = escaped.substring(matcher.start(), matcher.start() + 1);
            String replacement;
            if ("@".equals(sigil)) {
                if (name.length() < 3 || name.length() > MAX_MENTION_LENGTH) {
                    replacement = Matcher.quoteReplacement(sigil + name);
                } else {
                    replacement = "<a class=\"mention\" href=\"/u/" + name + "\">@"
                            + name + "</a>";
                }
            } else {
                if (name.length() > MAX_TAG_LENGTH) {
                    replacement = Matcher.quoteReplacement(sigil + name);
                } else {
                    replacement = "<a class=\"hashtag\" href=\"/tag/"
                            + name.toLowerCase() + "\">#" + name + "</a>";
                }
            }
            matcher.appendReplacement(out, replacement);
        }
        matcher.appendTail(out);
        return out.toString().replace("\r\n", "\n").replace("\n", "<br>");
    }

    /**
     * Removes all HTML tags from a string. Used only for plain-text contexts
     * such as meta descriptions; the application never relies on this for
     * rendering untrusted post bodies.
     *
     * @param value input text
     * @return text without angle-bracket tags
     */
    public static String stripTags(String value) {
        return value == null ? "" : value.replaceAll("<[^>]*>", "");
    }
}
