package com.chatterstream.service;

import com.chatterstream.model.Post;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.util.HashtagParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Calculates trending hashtags for the sidebar.
 *
 * <p>Only posts created within the last 24 hours are counted. Ties are broken
 * alphabetically so the sidebar is stable between requests.</p>
 */
public final class TrendingService {

    private static final long WINDOW_MILLIS = 24L * 60L * 60L * 1000L;

    private final PostRepository posts;

    /**
     * Creates the service.
     *
     * @param posts post repository
     */
    public TrendingService(PostRepository posts) {
        this.posts = posts;
    }

    /**
     * Counts occurrences of one tag inside the trending window.
     *
     * @param tag tag without {@code #}
     * @return occurrences in the last 24 hours
     */
    public int count(String tag) {
        long now = System.currentTimeMillis();
        int count = 0;
        for (Post post : posts.all()) {
            if (post.createdAt() < now - WINDOW_MILLIS || post.isRepost()) {
                continue;
            }
            if (HashtagParser.extractHashtags(post.content()).contains(tag)) {
                count++;
            }
        }
        return count;
    }

    /**
     * A hashtag and its current occurrence count.
     *
     * @param tag tag without {@code #}
     * @param count occurrences
     */
    public record TagCount(String tag, int count) {
    }

    /**
     * Returns the top tags in the last 24 hours.
     *
     * @param limit maximum tags
     * @return sorted tag counts
     */
    public List<TagCount> topTags(int limit) {
        return topTags(limit, System.currentTimeMillis());
    }

    /**
     * Returns the top tags relative to a supplied clock value, for tests.
     *
     * @param limit maximum tags
     * @param now reference time
     * @return sorted tag counts
     */
    public List<TagCount> topTags(int limit, long now) {
        Map<String, Integer> counts = new HashMap<>();
        for (Post post : posts.all()) {
            if (post.createdAt() < now - WINDOW_MILLIS || post.isRepost()) {
                continue;
            }
            for (String tag : HashtagParser.extractHashtags(post.content())) {
                counts.merge(tag, 1, Integer::sum);
            }
        }
        List<TagCount> result = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            result.add(new TagCount(entry.getKey(), entry.getValue()));
        }
        result.sort(Comparator.comparingInt(TagCount::count).reversed()
                .thenComparing(TagCount::tag));
        return result.size() > limit
                ? new ArrayList<>(result.subList(0, limit))
                : result;
    }
}
