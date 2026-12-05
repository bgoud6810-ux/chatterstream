package com.chatterstream.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Sliding-window rate limiter used to cap post creation per account.
 *
 * <p>Each user id maps to a deque of recent post timestamps. Entries older than
 * the window are discarded on every check. The implementation is synchronised
 * because HTTP requests are served by multiple worker threads.</p>
 */
public final class RateLimiter {

    private final int limit;
    private final long windowMillis;
    private final Map<String, Deque<Long>> hits = new HashMap<>();

    /**
     * Creates a limiter.
     *
     * @param limit maximum events per window
     * @param windowMillis window size in milliseconds
     */
    public RateLimiter(int limit, long windowMillis) {
        if (limit <= 0 || windowMillis <= 0) {
            throw new IllegalArgumentException("limit and window must be positive");
        }
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    /**
     * Tries to record an event for a key.
     *
     * @param key usually a user id
     * @return true when allowed, false when the limit has been reached
     */
    public synchronized boolean tryAcquire(String key) {
        long now = System.currentTimeMillis();
        Deque<Long> events = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!events.isEmpty() && events.peekFirst() <= now - windowMillis) {
            events.removeFirst();
        }
        if (events.size() >= limit) {
            return false;
        }
        events.addLast(now);
        return true;
    }

    /**
     * Clears the history for a key.
     *
     * @param key key to reset
     */
    public synchronized void reset(String key) {
        hits.remove(key);
    }

    /**
     * Returns the configured limit.
     *
     * @return maximum events per window
     */
    public int limit() {
        return limit;
    }

    /**
     * Returns the configured window.
     *
     * @return window in milliseconds
     */
    public long windowMillis() {
        return windowMillis;
    }
}
