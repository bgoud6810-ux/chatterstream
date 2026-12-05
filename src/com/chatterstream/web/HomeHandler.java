package com.chatterstream.web;

import com.chatterstream.service.FeedService;
import java.io.IOException;

/**
 * Renders the global and following feeds.
 */
public final class HomeHandler {

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public HomeHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Renders a feed.
     *
     * @param ctx request context
     * @param following true for the following feed
     * @throws IOException on write failure
     */
    public void show(RequestContext ctx, boolean following) throws IOException {
        if (following && !ctx.isLoggedIn()) {
            ctx.session().flash("error", "Please log in to see your following feed.");
            ctx.redirect("/login");
            return;
        }
        FeedService.FeedPage feed = following
                ? ctx.services().feeds.following(ctx.currentUser().id(), ctx.page())
                : ctx.services().feeds.global(ctx.page(),
                        ctx.isLoggedIn() ? ctx.currentUser().id() : null);
        ctx.html(200, renderer.home(ctx, feed, following));
    }
}
