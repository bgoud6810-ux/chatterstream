package com.chatterstream.web;

import java.io.IOException;

/**
 * Renders search results.
 */
public final class SearchHandler {

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public SearchHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Searches users, chats and hashtags.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void show(RequestContext ctx) throws IOException {
        var results = ctx.services().search.search(ctx.query("q"),
                ctx.isLoggedIn() ? ctx.currentUser().id() : null);
        ctx.html(200, renderer.search(ctx, results));
    }
}
