package com.chatterstream.web;

import com.chatterstream.model.User;
import com.chatterstream.service.FeedService;
import com.chatterstream.service.TrendingService;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Explore and reels pages.
 */
public final class DiscoverHandler {

    /** A named group of related hashtags. */
    public record HashtagGroup(String title, List<String> tags) {
    }

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public DiscoverHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Renders the six-section explore page.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void explore(RequestContext ctx) throws IOException {
        String viewer = ctx.isLoggedIn() ? ctx.currentUser().id() : null;
        FeedService.FeedPage reels = ctx.services().feeds.reels(1, viewer);
        FeedService.FeedPage photos = ctx.services().feeds.photos(1, viewer);
        FeedService.FeedPage latest = ctx.services().feeds.global(1, viewer);
        List<TrendingService.TagCount> trends = ctx.services().trending.topTags(10);
        List<User> suggestions;
        if (viewer != null) {
            suggestions = ctx.services().feeds.suggestUsers(viewer, 6);
        } else {
            suggestions = ctx.services().auth.allUsers();
            if (suggestions.size() > 6) {
                suggestions = suggestions.subList(0, 6);
            }
        }
        Map<String, List<String>> groups = new LinkedHashMap<>();
        groups.put("Outdoors & travel", List.of(
                "hike", "travel", "sunset", "mountains", "coast", "camping"));
        groups.put("Food & drink", List.of(
                "food", "coffee", "recipe", "baking", "brunch", "streetfood"));
        groups.put("Fitness & wellbeing", List.of(
                "fitness", "yoga", "running", "wellness", "cycling", "swim"));
        groups.put("Creative corner", List.of(
                "photography", "art", "design", "music", "books", "ceramics"));
        groups.put("City life", List.of(
                "city", "street", "architecture", "market", "weekend", "vintage"));
        ctx.html(200, renderer.explore(ctx, reels, photos, latest, trends, groups, suggestions));
    }

    /**
     * Renders the vertical reels feed.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void reels(RequestContext ctx) throws IOException {
        String viewer = ctx.isLoggedIn() ? ctx.currentUser().id() : null;
        FeedService.FeedPage feed = ctx.services().feeds.reels(ctx.page(), viewer);
        ctx.html(200, renderer.reels(ctx, feed));
    }
}
