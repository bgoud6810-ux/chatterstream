package com.chatterstream.service;

import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.repository.UserRepository;
import com.chatterstream.util.HashtagParser;
import com.chatterstream.util.Validator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cross-entity search over users, post bodies and hashtags.
 *
 * <p>Results are deliberately capped so a broad query cannot produce an
 * unbounded page. Post results reuse {@link FeedService.FeedItem} and therefore
 * render exactly like feed cards.</p>
 */
public final class SearchService {

    private static final int USER_LIMIT = 10;
    private static final int POST_LIMIT = 20;
    private static final int TAG_LIMIT = 20;

    private final UserRepository users;
    private final PostRepository posts;
    private final FeedService feeds;

    /**
     * Creates the service.
     *
     * @param users user repository
     * @param posts post repository
     * @param feeds feed service used to build render-ready cards
     */
    public SearchService(UserRepository users, PostRepository posts, FeedService feeds) {
        this.users = users;
        this.posts = posts;
        this.feeds = feeds;
    }

    /**
     * Complete search result set.
     *
     * @param query normalised query
     * @param users matching users
     * @param posts matching posts
     * @param tags matching hashtags with all-time counts
     */
    public record SearchResults(String query, List<User> users,
                                List<FeedService.FeedItem> posts,
                                List<TrendingService.TagCount> tags) {
        public boolean isEmpty() {
            return users.isEmpty() && posts.isEmpty() && tags.isEmpty();
        }
    }

    /**
     * Performs a case-insensitive search.
     *
     * @param rawQuery raw query
     * @param viewerId current viewer or {@code null}
     * @return results
     */
    public SearchResults search(String rawQuery, String viewerId) {
        String query = Validator.sanitizeSearch(rawQuery);
        if (query.isEmpty()) {
            return new SearchResults(query, List.of(), List.of(), List.of());
        }
        String needle = query.toLowerCase(Locale.ROOT);
        String tagNeedle = needle.startsWith("#") ? needle.substring(1) : needle;

        List<User> matchedUsers = new ArrayList<>();
        for (User user : users.all()) {
            if (user.username().toLowerCase(Locale.ROOT).contains(needle)
                    || user.bio().toLowerCase(Locale.ROOT).contains(needle)) {
                matchedUsers.add(user);
            }
        }
        matchedUsers.sort(Comparator.comparing(User::username,
                String.CASE_INSENSITIVE_ORDER));
        if (matchedUsers.size() > USER_LIMIT) {
            matchedUsers = new ArrayList<>(matchedUsers.subList(0, USER_LIMIT));
        }

        List<Post> matchingPosts = new ArrayList<>();
        for (Post post : posts.all()) {
            Post display = post.isRepost()
                    ? posts.findById(post.repostOfId()).orElse(null)
                    : post;
            if (display != null && display.content().toLowerCase(Locale.ROOT).contains(needle)) {
                matchingPosts.add(post);
            }
        }
        matchingPosts.sort(Comparator.comparingLong(Post::createdAt).reversed());
        List<FeedService.FeedItem> postItems = new ArrayList<>();
        for (Post post : matchingPosts) {
            FeedService.FeedItem item = feeds.buildItem(post, viewerId);
            if (item != null) {
                postItems.add(item);
            }
            if (postItems.size() >= POST_LIMIT) {
                break;
            }
        }

        Map<String, Integer> tagCounts = new HashMap<>();
        for (Post post : posts.all()) {
            if (post.isRepost()) {
                continue;
            }
            for (String tag : HashtagParser.extractHashtags(post.content())) {
                tagCounts.merge(tag, 1, Integer::sum);
            }
        }
        List<TrendingService.TagCount> matchedTags = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : tagCounts.entrySet()) {
            if (entry.getKey().contains(tagNeedle)) {
                matchedTags.add(new TrendingService.TagCount(entry.getKey(), entry.getValue()));
            }
        }
        matchedTags.sort(Comparator.comparingInt(TrendingService.TagCount::count).reversed()
                .thenComparing(TrendingService.TagCount::tag));
        if (matchedTags.size() > TAG_LIMIT) {
            matchedTags = new ArrayList<>(matchedTags.subList(0, TAG_LIMIT));
        }

        return new SearchResults(query, matchedUsers, postItems, matchedTags);
    }
}
