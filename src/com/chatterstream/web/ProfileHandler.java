package com.chatterstream.web;

import com.chatterstream.exception.ValidationException;
import com.chatterstream.model.User;
import com.chatterstream.service.FeedService;
import com.chatterstream.util.Validator;
import java.io.IOException;
import java.util.Optional;

/**
 * Profiles, biographies and follow toggles.
 */
public final class ProfileHandler {

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public ProfileHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Shows a profile and its posts.
     *
     * @param ctx request context
     * @param username profile username
     * @throws IOException on write failure
     */
    public void show(RequestContext ctx, String username) throws IOException {
        render(ctx, username, "videos".equalsIgnoreCase(ctx.query("filter")));
    }

    /**
     * Shows the profile's video-only tab.
     *
     * @param ctx request context
     * @param username profile username
     * @throws IOException on write failure
     */
    public void showVideos(RequestContext ctx, String username) throws IOException {
        render(ctx, username, true);
    }

    private void render(RequestContext ctx, String username, boolean videosOnly)
            throws IOException {
        Optional<User> profile = ctx.services().auth.findByUsername(username);
        if (profile.isEmpty()) {
            ctx.html(404, renderer.error(ctx, 404, "No user called @" + username + " exists."));
            return;
        }
        User user = profile.get();
        String viewer = ctx.isLoggedIn() ? ctx.currentUser().id() : null;
        FeedService.FeedPage feed = videosOnly
                ? ctx.services().feeds.profileVideos(username, ctx.page(), viewer)
                        .orElse(new FeedService.FeedPage(java.util.List.of(), 1, 1, 0))
                : ctx.services().feeds.profile(username, ctx.page(), viewer)
                        .orElse(new FeedService.FeedPage(java.util.List.of(), 1, 1, 0));
        boolean following = ctx.isLoggedIn()
                && ctx.services().auth.isFollowing(ctx.currentUser().id(), user.id());
        ctx.html(200, renderer.profile(ctx, user, feed, following, videosOnly));
    }

    /**
     * Toggles follow/unfollow.
     *
     * @param ctx request context
     * @param username profile username
     * @throws IOException on write failure
     */
    public void follow(RequestContext ctx, String username) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        try {
            boolean following = ctx.services().auth.toggleFollow(ctx.currentUser().id(), username);
            ctx.session().flash("success", following
                    ? "Now following @" + username + "."
                    : "Unfollowed @" + username + ".");
        } catch (ValidationException e) {
            ctx.session().flash("error", e.getMessage());
        }
        String next = Validator.safeRedirect(ctx.form("next"), "/u/" + username);
        ctx.redirect(next);
    }

    /**
     * Updates the profile owner's bio.
     *
     * @param ctx request context
     * @param username profile username
     * @throws IOException on write failure
     */
    public void updateBio(RequestContext ctx, String username) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        User target = ctx.services().auth.findByUsername(username).orElse(null);
        if (target == null) {
            ctx.html(404, renderer.error(ctx, 404, "That user does not exist."));
            return;
        }
        if (!target.id().equals(ctx.currentUser().id())) {
            ctx.html(403, renderer.error(ctx, 403, "You can only edit your own bio."));
            return;
        }
        try {
            ctx.services().auth.updateBio(target.id(), ctx.form("bio"));
            ctx.session().flash("success", "Bio updated.");
        } catch (ValidationException e) {
            ctx.session().flash("error", e.getMessage());
        }
        ctx.redirect("/u/" + username);
    }
}
