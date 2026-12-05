package com.chatterstream.model;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A registered account.
 *
 * <p>The password is never stored in plain text: only a PBKDF2 hash and its
 * per-user salt are persisted. Follow relationships are kept as two sets of
 * user ids for O(1) lookups while remaining easy to serialise.</p>
 */
public final class User {

    private final String id;
    private final String username;
    private final String passwordHash;
    private final String salt;
    private final long createdAt;
    private volatile String bio;
    private final Set<String> following = ConcurrentHashMap.newKeySet();
    private final Set<String> followers = ConcurrentHashMap.newKeySet();

    /**
     * Full constructor used by the repository when loading.
     *
     * @param id stable user id
     * @param username unique username
     * @param passwordHash Base64 PBKDF2 hash
     * @param salt Base64 salt
     * @param bio short profile biography
     * @param createdAt creation time in epoch milliseconds
     */
    public User(String id, String username, String passwordHash, String salt,
                String bio, long createdAt) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.salt = salt;
        this.bio = bio == null ? "" : bio;
        this.createdAt = createdAt;
    }

    /**
     * Creates a brand new account with a random id.
     *
     * @param username validated username
     * @param passwordHash Base64 hash
     * @param salt Base64 salt
     * @param createdAt creation time
     * @return new user
     */
    public static User create(String username, String passwordHash, String salt, long createdAt) {
        return new User(UUID.randomUUID().toString(), username, passwordHash, salt, "", createdAt);
    }

    public String id() {
        return id;
    }

    public String username() {
        return username;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public String salt() {
        return salt;
    }

    public String bio() {
        return bio;
    }

    public long createdAt() {
        return createdAt;
    }

    /**
     * Updates the biography.
     *
     * @param bio validated biography
     */
    public void setBio(String bio) {
        this.bio = bio == null ? "" : bio;
    }

    /**
     * Adds a user id to the following set.
     *
     * @param userId target id
     */
    public void addFollowing(String userId) {
        if (userId != null && !userId.equals(id)) {
            following.add(userId);
        }
    }

    /**
     * Removes a user id from the following set.
     *
     * @param userId target id
     */
    public void removeFollowing(String userId) {
        following.remove(userId);
    }

    /**
     * Adds a follower id.
     *
     * @param userId follower id
     */
    public void addFollower(String userId) {
        if (userId != null && !userId.equals(id)) {
            followers.add(userId);
        }
    }

    /**
     * Removes a follower id.
     *
     * @param userId follower id
     */
    public void removeFollower(String userId) {
        followers.remove(userId);
    }

    /**
     * Read-only view of followed user ids.
     *
     * @return unmodifiable set
     */
    public Set<String> followingIds() {
        return Collections.unmodifiableSet(following);
    }

    /**
     * Read-only view of follower ids.
     *
     * @return unmodifiable set
     */
    public Set<String> followerIds() {
        return Collections.unmodifiableSet(followers);
    }

    public int followingCount() {
        return following.size();
    }

    public int followerCount() {
        return followers.size();
    }

    /**
     * Determines whether this user follows another user.
     *
     * @param userId target user id
     * @return true when followed
     */
    public boolean isFollowing(String userId) {
        return following.contains(userId);
    }
}
