package com.chatterstream.repository;

import com.chatterstream.model.User;
import com.chatterstream.util.FileStore;
import com.chatterstream.util.Tsv;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Thread-safe in-memory user store backed by an atomically rewritten TSV file.
 *
 * <p>File layout (one user per line, tab separated):</p>
 * <pre>
 * id  username  passwordHash  salt  bio  createdAt  followingIds  followerIds
 * </pre>
 * <p>All text fields are escaped with {@link Tsv}. Follow lists are
 * comma-separated UUIDs. The repository holds a read/write lock via
 * {@code synchronized}; every mutation persists immediately.</p>
 */
public final class UserRepository {

    private final Path file;
    private final Map<String, User> byId = new LinkedHashMap<>();
    private final Map<String, User> byUsername = new LinkedHashMap<>();

    /**
     * Loads users from disk, creating the parent directory if needed.
     *
     * @param file TSV file path
     */
    public UserRepository(Path file) {
        this.file = file;
        load();
    }

    /**
     * Adds a user when the username is free.
     *
     * @param user new user
     * @return true when added, false on duplicate username
     */
    public synchronized boolean add(User user) {
        String key = user.username().toLowerCase(Locale.ROOT);
        if (byUsername.containsKey(key)) {
            return false;
        }
        byId.put(user.id(), user);
        byUsername.put(key, user);
        save();
        return true;
    }

    /**
     * Finds a user by id.
     *
     * @param id user id
     * @return optional user
     */
    public synchronized Optional<User> findById(String id) {
        return Optional.ofNullable(id == null ? null : byId.get(id));
    }

    /**
     * Finds a user by username (case-insensitive).
     *
     * @param username username
     * @return optional user
     */
    public synchronized Optional<User> findByUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byUsername.get(username.trim().toLowerCase(Locale.ROOT)));
    }

    /**
     * Returns all users in registration order.
     *
     * @return copy of the user list
     */
    public synchronized List<User> all() {
        return new ArrayList<>(byId.values());
    }

    /**
     * Returns the number of registered users.
     *
     * @return user count
     */
    public synchronized int count() {
        return byId.size();
    }

    /**
     * Creates a directed follow edge and persists it.
     *
     * @param followerId follower
     * @param targetId followed user
     * @return true when the edge is new
     */
    public synchronized boolean follow(String followerId, String targetId) {
        User follower = byId.get(followerId);
        User target = byId.get(targetId);
        if (follower == null || target == null || followerId.equals(targetId)) {
            return false;
        }
        boolean changed = !follower.isFollowing(targetId);
        follower.addFollowing(targetId);
        target.addFollower(followerId);
        if (changed) {
            save();
        }
        return changed;
    }

    /**
     * Removes a directed follow edge and persists the change.
     *
     * @param followerId follower
     * @param targetId followed user
     * @return true when an edge was removed
     */
    public synchronized boolean unfollow(String followerId, String targetId) {
        User follower = byId.get(followerId);
        User target = byId.get(targetId);
        if (follower == null || target == null) {
            return false;
        }
        boolean changed = follower.isFollowing(targetId);
        follower.removeFollowing(targetId);
        target.removeFollower(followerId);
        if (changed) {
            save();
        }
        return changed;
    }

    /**
     * Updates a user's biography and persists the change.
     *
     * @param userId user id
     * @param bio validated biography
     * @return true when the user exists
     */
    public synchronized boolean updateBio(String userId, String bio) {
        User user = byId.get(userId);
        if (user == null) {
            return false;
        }
        user.setBio(bio);
        save();
        return true;
    }

    /**
     * Removes every account and persists the empty store. Used when an older
     * demo seed is replaced by a newer one.
     */
    public synchronized void clear() {
        byId.clear();
        byUsername.clear();
        save();
    }

    /**
     * Persists all users atomically.
     */
    public synchronized void save() {
        List<String> lines = new ArrayList<>();
        lines.add("# Chatter Stream users v1");
        for (User user : byId.values()) {
            lines.add(String.join("\t",
                    Tsv.escape(user.id()),
                    Tsv.escape(user.username()),
                    Tsv.escape(user.passwordHash()),
                    Tsv.escape(user.salt()),
                    Tsv.escape(user.bio()),
                    Long.toString(user.createdAt()),
                    String.join(",", user.followingIds()),
                    String.join(",", user.followerIds())));
        }
        try {
            FileStore.writeLines(file, lines);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save users to " + file, e);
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
                if (parts.length != 8) {
                    continue;
                }
                User user = new User(
                        Tsv.unescape(parts[0]),
                        Tsv.unescape(parts[1]),
                        Tsv.unescape(parts[2]),
                        Tsv.unescape(parts[3]),
                        Tsv.unescape(parts[4]),
                        parseLong(parts[5]));
                for (String id : splitIds(parts[6])) {
                    user.addFollowing(id);
                }
                for (String id : splitIds(parts[7])) {
                    user.addFollower(id);
                }
                byId.put(user.id(), user);
                byUsername.put(user.username().toLowerCase(Locale.ROOT), user);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not load users from " + file, e);
        }
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static List<String> splitIds(String value) {
        List<String> ids = new ArrayList<>();
        if (value == null || value.isEmpty()) {
            return ids;
        }
        for (String id : value.split(",")) {
            if (!id.isBlank()) {
                ids.add(id);
            }
        }
        return ids;
    }
}
