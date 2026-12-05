package com.chatterstream.web;

import com.chatterstream.exception.ValidationException;
import com.chatterstream.service.FeedService;
import com.chatterstream.util.Validator;
import java.io.IOException;

/**
 * Renders hashtag feeds.
 */
public final class TagHandler {

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public TagHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Shows all chats using a hashtag.
     *
     * @param ctx request context
     * @param rawTag raw path segment
     * @throws IOException on write failure
     */
    public void show(RequestContext ctx, String rawTag) throws IOException {
        String tag;
        try {
            tag = Validator.requireTag(rawTag);
        } catch (ValidationException e) {
            ctx.html(404, renderer.error(ctx, 404, "That hashtag is not valid."));
            return;
        }
        FeedService.FeedPage feed = ctx.services().feeds.tag(tag, ctx.page(),
                ctx.isLoggedIn() ? ctx.currentUser().id() : null);
        ctx.html(200, renderer.tag(ctx, tag, feed));
    }
}
