package com.chatterstream.web;

import com.chatterstream.model.Post;
import com.chatterstream.service.FeedService;
import java.io.IOException;
import java.util.Optional;

/**
 * Dedicated page for one photo attached to a post.
 */
public final class PhotoHandler {

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public PhotoHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Shows a photo with its post context.
     *
     * @param ctx request context
     * @param imageId image id
     * @throws IOException on write failure
     */
    public void show(RequestContext ctx, String imageId) throws IOException {
        Optional<Post> post = ctx.services().postRepository().findByImageId(imageId);
        if (post.isEmpty()) {
            ctx.html(404, renderer.error(ctx, 404, "That photo could not be found."));
            return;
        }
        FeedService.FeedItem item = ctx.services().feeds.buildItem(post.get(),
                ctx.isLoggedIn() ? ctx.currentUser().id() : null);
        if (item == null) {
            ctx.html(404, renderer.error(ctx, 404, "That photo could not be found."));
            return;
        }
        ctx.html(200, renderer.photo(ctx, item, imageId));
    }
}
