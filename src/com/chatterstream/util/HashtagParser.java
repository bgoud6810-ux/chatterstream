package com.chatterstream.util;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts hashtags and mentions from post bodies.
 *
 * <p>Parsing is intentionally conservative: identifiers may contain only
 * ASCII letters, digits and underscores, must not be preceded by a word
 * character (so e-mail addresses are ignored), and mention names must be
 * 3-20 characters to match the username rules.</p>
 */
public final class HashtagParser {

    private static final Pattern HASHTAG =
            Pattern.compile("(?<![A-Za-z0-9_])#([A-Za-z0-9_]{1,50})");
    private static final Pattern MENTION =
            Pattern.compile("(?<![A-Za-z0-9_])@([A-Za-z0-9_]{3,20})");

    private HashtagParser() {
        // utility class
    }

    /**
     * Extracts distinct, lower-case hashtags in order of first appearance.
     *
     * @param text post content
     * @return ordered set of tags without the leading {@code #}
     */
    public static Set<String> extractHashtags(String text) {
        Set<String> tags = new LinkedHashSet<>();
        if (text == null) {
            return tags;
        }
        Matcher matcher = HASHTAG.matcher(text);
        while (matcher.find()) {
            tags.add(matcher.group(1).toLowerCase(Locale.ROOT));
        }
        return tags;
    }

    /**
     * Extracts distinct, lower-case mention usernames in order of appearance.
     *
     * @param text post content
     * @return ordered set of usernames without the leading {@code @}
     */
    public static Set<String> extractMentions(String text) {
        Set<String> mentions = new LinkedHashSet<>();
        if (text == null) {
            return mentions;
        }
        Matcher matcher = MENTION.matcher(text);
        while (matcher.find()) {
            mentions.add(matcher.group(1).toLowerCase(Locale.ROOT));
        }
        return mentions;
    }
}
