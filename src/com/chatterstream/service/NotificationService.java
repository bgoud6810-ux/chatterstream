package com.chatterstream.service;

import com.chatterstream.model.Notification;
import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.repository.NotificationRepository;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.repository.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Creates, lists and reads notifications.
 *
 * <p>Self-notifications are suppressed centrally, so every caller can notify
 * without repeating that rule. The service resolves actor and post details for
 * the web layer, which keeps handlers free of repository access.</p>
 */
public final class NotificationService {

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final PostRepository posts;

    /**
     * Creates the service.
     *
     * @param notifications notification repository
     * @param users user repository
     * @param posts post repository
     */
    public NotificationService(NotificationRepository notifications,
                               UserRepository users,
                               PostRepository posts) {
        this.notifications = notifications;
        this.users = users;
        this.posts = posts;
    }

    /**
     * View model pairing a notification with its actor and related post.
     *
     * @param notification raw notification
     * @param actor user who acted
     * @param post related post or {@code null}
     */
    public record NotificationView(Notification notification, User actor, Post post) {
    }

    /**
     * Creates a notification unless the recipient is the actor.
     *
     * @param recipientId user being notified
     * @param actorId user who acted
     * @param type category
     * @param postId related post id or {@code null}
     */
    public void notify(String recipientId, String actorId, Notification.Type type, String postId) {
        if (recipientId == null || actorId == null || recipientId.equals(actorId)) {
            return;
        }
        notifications.add(Notification.create(recipientId, actorId, type, postId,
                System.currentTimeMillis()));
    }

    /**
     * Returns the newest notifications for a user with display details.
     *
     * @param userId recipient
     * @return newest-first views, at most 100
     */
    public List<NotificationView> list(String userId) {
        List<NotificationView> result = new ArrayList<>();
        for (Notification notification : notifications.forRecipient(userId, 100)) {
            Optional<User> actor = users.findById(notification.actorId());
            if (actor.isEmpty()) {
                continue;
            }
            Post post = notification.postId() == null
                    ? null
                    : posts.findById(notification.postId()).orElse(null);
            result.add(new NotificationView(notification, actor.get(), post));
        }
        return result;
    }

    /**
     * Returns the current unread badge count.
     *
     * @param userId recipient
     * @return unread notifications
     */
    public int unreadCount(String userId) {
        return userId == null ? 0 : notifications.unreadCount(userId);
    }

    /**
     * Marks every notification for a user as read.
     *
     * @param userId recipient
     * @return number changed
     */
    public int markAllRead(String userId) {
        return notifications.markAllRead(userId);
    }
}
