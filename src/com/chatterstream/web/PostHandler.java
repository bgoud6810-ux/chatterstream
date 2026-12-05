package com.chatterstream.web;

import com.chatterstream.exception.ValidationException;
import com.chatterstream.media.MediaStore;
import com.chatterstream.model.Post;
import com.chatterstream.service.FeedService;
import com.chatterstream.util.Validator;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Creating, viewing, editing, deleting, liking and reposting chats.
 */
public final class PostHandler {

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public PostHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Creates a post or reply.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void create(RequestContext ctx) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.session().flash("error", "Please log in to post.");
            ctx.redirect("/login");
            return;
        }
        String content = ctx.form("content");
        String parentId = ctx.form("parentId");
        String resolvedParent = parentId.isBlank() ? null : parentId;
        List<MultipartParser.Upload> videos = nonEmpty(ctx.uploads("video"));
        List<MultipartParser.Upload> images = nonEmpty(ctx.uploads("images"));
        MediaStore media = ctx.services().mediaStore;
        String videoId = null;
        long duration = 0L;
        long videoSize = 0L;
        List<String> imageIds = new ArrayList<>();
        try {
            if (videos.size() > 1) {
                throw new ValidationException("Only one video can be attached to a chat.");
            }
            if (images.size() > MediaStore.MAX_IMAGES) {
                throw new ValidationException("You can attach up to four photos.");
            }
            if (!videos.isEmpty()) {
                MediaStore.StoredVideo stored = media.storeVideo(videos.get(0).tempFile());
                videoId = stored.id();
                duration = stored.durationMs();
                videoSize = stored.sizeBytes();
            }
            for (MultipartParser.Upload image : images) {
                MediaStore.StoredImage stored = media.storeImage(image.tempFile());
                imageIds.add(stored.id());
            }
            Post post = videos.isEmpty() && images.isEmpty()
                    ? ctx.services().postService.create(ctx.currentUser().id(), content,
                            resolvedParent)
                    : ctx.services().postService.createWithMedia(ctx.currentUser().id(), content,
                            resolvedParent, videoId, duration, videoSize, imageIds);
            ctx.session().flash("success",
                    post.isReply() ? "Reply posted." : "Your chat is live.");
            ctx.redirect(post.parentId() == null ? "/" : "/post/" + post.parentId());
        } catch (ValidationException e) {
            media.deleteAll(videoId, imageIds);
            ctx.session().flash("error", e.getMessage());
            String target = parentId.isBlank() ? "/" : "/post/" + parentId;
            ctx.redirect(target);
        } catch (IOException e) {
            media.deleteAll(videoId, imageIds);
            ctx.session().flash("error", "Could not save the upload. Please try again.");
            String target = parentId.isBlank() ? "/" : "/post/" + parentId;
            ctx.redirect(target);
        }
    }

    private static List<MultipartParser.Upload> nonEmpty(List<MultipartParser.Upload> uploads) {
        List<MultipartParser.Upload> result = new ArrayList<>();
        for (MultipartParser.Upload upload : uploads) {
            if (upload.size() > 0L && upload.fileName() != null && !upload.fileName().isBlank()) {
                result.add(upload);
            }
        }
        return result;
    }

    /**
     * Shows a conversation.
     *
     * @param ctx request context
     * @param postId root or reply id
     * @throws IOException on write failure
     */
    public void showThread(RequestContext ctx, String postId) throws IOException {
        List<FeedService.FeedItem> items = ctx.services().feeds.thread(postId,
                ctx.isLoggedIn() ? ctx.currentUser().id() : null);
        if (items.isEmpty()) {
            ctx.html(404, renderer.error(ctx, 404, "That chat could not be found."));
            return;
        }
        ctx.html(200, renderer.thread(ctx, items));
    }

    /**
     * Shows the edit form for an owned post.
     *
     * @param ctx request context
     * @param postId post id
     * @throws IOException on write failure
     */
    public void showEdit(RequestContext ctx, String postId) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        try {
            Post post = ctx.services().postService.requireEditable(ctx.currentUser().id(), postId);
            ctx.html(200, renderer.editPost(ctx, post));
        } catch (ValidationException e) {
            ctx.html(403, renderer.error(ctx, 403, e.getMessage()));
        }
    }

    /**
     * Saves an edited post.
     *
     * @param ctx request context
     * @param postId post id
     * @throws IOException on write failure
     */
    public void edit(RequestContext ctx, String postId) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        try {
            ctx.services().postService.edit(ctx.currentUser().id(), postId, ctx.form("content"));
            ctx.session().flash("success", "Chat updated.");
            ctx.redirect("/post/" + postId);
        } catch (ValidationException e) {
            ctx.session().flash("error", e.getMessage());
            ctx.redirect("/post/" + postId + "/edit");
        }
    }

    /**
     * Deletes an owned post and its conversation.
     *
     * @param ctx request context
     * @param postId post id
     * @throws IOException on write failure
     */
    public void delete(RequestContext ctx, String postId) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        String parentId = ctx.services().postService.find(postId)
                .map(Post::parentId)
                .orElse(null);
        try {
            int removed = ctx.services().postService.delete(ctx.currentUser().id(), postId);
            ctx.session().flash("success", removed == 1
                    ? "Chat deleted."
                    : "Chat and " + (removed - 1) + " connected items deleted.");
        } catch (ValidationException e) {
            ctx.session().flash("error", e.getMessage());
        }
        ctx.redirect(parentId == null ? "/" : "/post/" + parentId);
    }

    /**
     * Toggles a like.
     *
     * @param ctx request context
     * @param postId post id
     * @throws IOException on write failure
     */
    public void like(RequestContext ctx, String postId) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        try {
            boolean liked = ctx.services().postService.toggleLike(ctx.currentUser().id(), postId);
            if (liked) {
                ctx.session().flash("success", "Liked.");
            }
        } catch (ValidationException e) {
            ctx.session().flash("error", e.getMessage());
        }
        String next = Validator.safeRedirect(ctx.form("next"), "/post/" + postId);
        ctx.redirect(next);
    }

    /**
     * Reposts another user's chat.
     *
     * @param ctx request context
     * @param postId post id
     * @throws IOException on write failure
     */
    public void repost(RequestContext ctx, String postId) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        try {
            ctx.services().postService.repost(ctx.currentUser().id(), postId);
            ctx.session().flash("success", "Reposted.");
        } catch (ValidationException e) {
            ctx.session().flash("error", e.getMessage());
        }
        String next = Validator.safeRedirect(ctx.form("next"), "/post/" + postId);
        ctx.redirect(next);
    }
}
