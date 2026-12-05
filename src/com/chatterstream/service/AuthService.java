package com.chatterstream.service;

import com.chatterstream.exception.AuthException;
import com.chatterstream.exception.ValidationException;
import com.chatterstream.model.Notification;
import com.chatterstream.model.User;
import com.chatterstream.repository.UserRepository;
import com.chatterstream.util.PasswordHasher;
import com.chatterstream.util.Validator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Registration, login, profile editing and follow relationships.
 *
 * <p>Passwords are hashed with PBKDF2 before they touch a repository. Login
 * failures return one generic message so usernames cannot be enumerated.
 * Follow changes notify the target user.</p>
 */
public final class AuthService {

    private final UserRepository users;
    private final NotificationService notifications;
    private final PasswordHasher hasher = new PasswordHasher();

    /**
     * Creates the service.
     *
     * @param users user repository
     * @param notifications notification service
     */
    public AuthService(UserRepository users, NotificationService notifications) {
        this.users = users;
        this.notifications = notifications;
    }

    /**
     * Registers a new account.
     *
     * @param username raw username
     * @param password raw password
     * @param confirmation repeated password, may be {@code null} for API use
     * @return created user
     * @throws ValidationException on validation or duplicate username
     */
    public User register(String username, String password, String confirmation) {
        String name = Validator.requireUsername(username);
        Validator.requirePassword(password);
        if (confirmation != null && !password.equals(confirmation)) {
            throw new ValidationException("Passwords do not match.");
        }
        if (users.findByUsername(name).isPresent()) {
            throw new ValidationException("That username is already taken.");
        }
        PasswordHasher.HashedPassword hashed = hasher.hash(password);
        User user = User.create(name, hashed.hash(), hashed.salt(), System.currentTimeMillis());
        if (!users.add(user)) {
            throw new ValidationException("That username is already taken.");
        }
        return user;
    }

    /**
     * Authenticates a user.
     *
     * @param username raw username
     * @param password raw password
     * @return authenticated user
     * @throws AuthException when credentials are invalid
     */
    public User login(String username, String password) {
        String name = username == null ? "" : username.trim();
        if (name.isEmpty() || password == null) {
            throw new AuthException("Invalid username or password.");
        }
        Optional<User> user = users.findByUsername(name);
        if (user.isPresent() && hasher.verify(password, user.get().passwordHash(), user.get().salt())) {
            return user.get();
        }
        throw new AuthException("Invalid username or password.");
    }

    /**
     * Looks up a user without throwing.
     *
     * @param id user id
     * @return optional user
     */
    public Optional<User> findById(String id) {
        return users.findById(id);
    }

    /**
     * Looks up a user by username.
     *
     * @param username username
     * @return optional user
     */
    public Optional<User> findByUsername(String username) {
        return users.findByUsername(username);
    }

    /**
     * Requires an existing user id, for session rehydration.
     *
     * @param id user id
     * @return user
     * @throws AuthException when the id is unknown
     */
    public User requireUser(String id) {
        return users.findById(id)
                .orElseThrow(() -> new AuthException("Please log in to continue."));
    }

    /**
     * Updates a biography after validation.
     *
     * @param userId owner
     * @param rawBio raw bio
     * @return updated user
     */
    public User updateBio(String userId, String rawBio) {
        String bio = Validator.sanitizeBio(rawBio);
        if (!users.updateBio(userId, bio)) {
            throw new AuthException("Please log in to continue.");
        }
        return requireUser(userId);
    }

    /**
     * Toggles a follow relationship.
     *
     * @param followerId current user
     * @param targetUsername profile being viewed
     * @return true when the current user now follows the target
     */
    public boolean toggleFollow(String followerId, String targetUsername) {
        User target = users.findByUsername(targetUsername)
                .orElseThrow(() -> new ValidationException("User not found."));
        if (target.id().equals(followerId)) {
            throw new ValidationException("You cannot follow yourself.");
        }
        User follower = requireUser(followerId);
        if (follower.isFollowing(target.id())) {
            users.unfollow(followerId, target.id());
            return false;
        }
        users.follow(followerId, target.id());
        notifications.notify(target.id(), followerId, Notification.Type.FOLLOW, null);
        return true;
    }

    /**
     * Checks a follow relationship.
     *
     * @param followerId follower
     * @param targetId target
     * @return true when followed
     */
    public boolean isFollowing(String followerId, String targetId) {
        return users.findById(followerId)
                .map(user -> user.isFollowing(targetId))
                .orElse(false);
    }

    /**
     * Returns every user, for admin-style views and seeding.
     *
     * @return users
     */
    public List<User> allUsers() {
        return users.all();
    }

    /**
     * Returns the number of registered accounts.
     *
     * @return user count
     */
    public int userCount() {
        return users.count();
    }

    /**
     * Finds a user by a case-insensitive username or id, used by notification
     * rendering when only a username is available.
     *
     * @param value username
     * @return optional user
     */
    public Optional<User> lookup(String value) {
        if (value == null) {
            return Optional.empty();
        }
        Optional<User> byName = users.findByUsername(value.toLowerCase(Locale.ROOT));
        return byName.isPresent() ? byName : users.findById(value);
    }
}
