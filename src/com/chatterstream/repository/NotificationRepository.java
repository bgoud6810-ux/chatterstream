package com.chatterstream.repository;

import com.chatterstream.model.Notification;
import com.chatterstream.util.FileStore;
import com.chatterstream.util.Tsv;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Thread-safe in-memory notification store with atomic TSV persistence.
 *
 * <p>File layout (one notification per line, tab separated):</p>
 * <pre>
 * id  recipientId  actorId  type  postId  createdAt  read
 * </pre>
 */
public final class NotificationRepository {

    private final Path file;
    private final Map<String, Notification> byId = new LinkedHashMap<>();

    /**
     * Loads notifications from disk.
     *
     * @param file TSV file path
     */
    public NotificationRepository(Path file) {
        this.file = file;
        load();
    }

    /**
     * Adds a notification and persists.
     *
     * @param notification new notification
     */
    public synchronized void add(Notification notification) {
        byId.put(notification.id(), notification);
        save();
    }

    /**
     * Returns notifications for a recipient, newest first.
     *
     * @param recipientId recipient id
     * @param limit maximum results
     * @return sorted list
     */
    public synchronized List<Notification> forRecipient(String recipientId, int limit) {
        List<Notification> result = new ArrayList<>();
        for (Notification notification : byId.values()) {
            if (notification.recipientId().equals(recipientId)) {
                result.add(notification);
            }
        }
        result.sort(Comparator.comparingLong(Notification::createdAt).reversed());
        if (result.size() > limit) {
            return new ArrayList<>(result.subList(0, limit));
        }
        return result;
    }

    /**
     * Counts unread notifications for a recipient.
     *
     * @param recipientId recipient
     * @return unread count
     */
    public synchronized int unreadCount(String recipientId) {
        int count = 0;
        for (Notification notification : byId.values()) {
            if (notification.recipientId().equals(recipientId) && !notification.isRead()) {
                count++;
            }
        }
        return count;
    }

    /**
     * Marks every notification of a recipient as read.
     *
     * @param recipientId recipient
     * @return number of notifications that changed state
     */
    public synchronized int markAllRead(String recipientId) {
        int changed = 0;
        for (Notification notification : byId.values()) {
            if (notification.recipientId().equals(recipientId) && !notification.isRead()) {
                notification.markRead();
                changed++;
            }
        }
        if (changed > 0) {
            save();
        }
        return changed;
    }

    /**
     * Returns all notifications, used by tests and diagnostics.
     *
     * @return copy of list
     */
    public synchronized List<Notification> all() {
        return new ArrayList<>(byId.values());
    }

    /**
     * Removes every notification and persists the empty store.
     */
    public synchronized void clear() {
        byId.clear();
        save();
    }

    /**
     * Persists all notifications atomically.
     */
    public synchronized void save() {
        List<String> lines = new ArrayList<>();
        lines.add("# Chatter Stream notifications v1");
        for (Notification notification : byId.values()) {
            lines.add(String.join("\t",
                    Tsv.escape(notification.id()),
                    Tsv.escape(notification.recipientId()),
                    Tsv.escape(notification.actorId()),
                    notification.type().name(),
                    Tsv.escape(notification.postId() == null ? "" : notification.postId()),
                    Long.toString(notification.createdAt()),
                    Boolean.toString(notification.isRead())));
        }
        try {
            FileStore.writeLines(file, lines);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save notifications to " + file, e);
        }
    }

    private void load() {
        try {
            List<String> lines = FileStore.readLines(file);
            for (String line : lines) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t", -1);
                if (parts.length != 7) {
                    continue;
                }
                Notification.Type type;
                try {
                    type = Notification.Type.valueOf(parts[3].toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                String postId = Tsv.unescape(parts[4]);
                Notification notification = new Notification(
                        Tsv.unescape(parts[0]),
                        Tsv.unescape(parts[1]),
                        Tsv.unescape(parts[2]),
                        type,
                        postId.isEmpty() ? null : postId,
                        parseLong(parts[5]),
                        Boolean.parseBoolean(parts[6]));
                byId.put(notification.id(), notification);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not load notifications from " + file, e);
        }
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
