package com.chatterstream.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formats timestamps as compact relative labels such as {@code 5m}, {@code 3h}
 * or {@code 2d}, falling back to a date for older content.
 */
public final class TimeFormatter {

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("MMM d", Locale.US).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DATE_YEAR =
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US).withZone(ZoneId.systemDefault());

    private TimeFormatter() {
        // utility class
    }

    /**
     * Formats a timestamp relative to now.
     *
     * @param epochMillis timestamp in milliseconds
     * @return short label
     */
    public static String relative(long epochMillis) {
        return relative(epochMillis, System.currentTimeMillis());
    }

    /**
     * Formats a timestamp relative to a supplied "now". Useful for tests.
     *
     * @param epochMillis timestamp in milliseconds
     * @param nowMillis current time in milliseconds
     * @return short label
     */
    public static String relative(long epochMillis, long nowMillis) {
        long delta = Math.max(0L, nowMillis - epochMillis);
        long seconds = delta / 1000L;
        if (seconds < 45) {
            return "just now";
        }
        long minutes = seconds / 60L;
        if (minutes < 60) {
            return minutes + "m";
        }
        long hours = minutes / 60L;
        if (hours < 24) {
            return hours + "h";
        }
        long days = hours / 24L;
        if (days < 7) {
            return days + "d";
        }
        Instant instant = Instant.ofEpochMilli(epochMillis);
        if (days < 365) {
            return DATE.format(instant);
        }
        return DATE_YEAR.format(instant);
    }

    /**
     * Human readable full timestamp used as a tooltip.
     *
     * @param epochMillis timestamp
     * @return full date and time
     */
    public static String absolute(long epochMillis) {
        return DateTimeFormatter.ofPattern("MMM d, yyyy 'at' HH:mm", Locale.US)
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(epochMillis));
    }
}
