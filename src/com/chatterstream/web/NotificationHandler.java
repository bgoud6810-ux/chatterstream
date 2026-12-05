package com.chatterstream.web;

import com.chatterstream.service.NotificationService;
import java.io.IOException;
import java.util.List;

/**
 * Notification centre and "mark all as read" action.
 */
public final class NotificationHandler {

    private final HtmlRenderer renderer;

    /**
     * Creates the handler.
     *
     * @param renderer HTML renderer
     */
    public NotificationHandler(HtmlRenderer renderer) {
        this.renderer = renderer;
    }

    /**
     * Lists notifications for the logged-in user.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void show(RequestContext ctx) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.session().flash("error", "Please log in to see notifications.");
            ctx.redirect("/login");
            return;
        }
        List<NotificationService.NotificationView> views =
                ctx.services().notificationService.list(ctx.currentUser().id());
        int unread = ctx.services().notificationService.unreadCount(ctx.currentUser().id());
        ctx.html(200, renderer.notifications(ctx, views, unread));
    }

    /**
     * Marks all notifications as read.
     *
     * @param ctx request context
     * @throws IOException on write failure
     */
    public void markAllRead(RequestContext ctx) throws IOException {
        if (!ctx.isLoggedIn()) {
            ctx.redirect("/login");
            return;
        }
        int changed = ctx.services().notificationService.markAllRead(ctx.currentUser().id());
        ctx.session().flash("success", changed == 0
                ? "No unread notifications."
                : "Marked " + changed + " notification" + (changed == 1 ? "" : "s") + " as read.");
        ctx.redirect("/notifications");
    }
}
