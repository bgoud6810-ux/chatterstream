package com.chatterstream;

import com.chatterstream.media.MediaStore;
import com.chatterstream.model.User;
import com.chatterstream.repository.NotificationRepository;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.repository.UserRepository;
import com.chatterstream.service.AuthService;
import com.chatterstream.service.FeedService;
import com.chatterstream.service.NotificationService;
import com.chatterstream.service.PostService;
import com.chatterstream.service.RateLimiter;
import com.chatterstream.service.SearchService;
import com.chatterstream.service.TrendingService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Isolated application instance for tests.
 *
 * <p>Every environment gets a fresh temp directory, so repositories, data files
 * and rate limits never leak between tests. Closing deletes the directory.</p>
 */
public final class TestEnv implements AutoCloseable {

    /** Temp data directory. */
    public final Path directory;
    /** User repository. */
    public final UserRepository users;
    /** Post repository. */
    public final PostRepository posts;
    /** Notification repository. */
    public final NotificationRepository notifications;
    /** Rate limiter (production settings). */
    public final RateLimiter rateLimiter;
    /** Media storage rooted in the temp directory. */
    public final MediaStore mediaStore;
    /** Auth service. */
    public final AuthService auth;
    /** Notification service. */
    public final NotificationService notificationService;
    /** Post service. */
    public final PostService postService;
    /** Feed service. */
    public final FeedService feeds;
    /** Search service. */
    public final SearchService search;
    /** Trending service. */
    public final TrendingService trending;

    private TestEnv(Path directory) {
        this.directory = directory;
        this.users = new UserRepository(directory.resolve("users.tsv"));
        this.posts = new PostRepository(directory.resolve("posts.tsv"));
        this.notifications = new NotificationRepository(directory.resolve("notifications.tsv"));
        this.rateLimiter = new RateLimiter(PostService.POST_LIMIT, PostService.POST_WINDOW_MILLIS);
        this.mediaStore = new MediaStore(directory);
        this.notificationService = new NotificationService(notifications, users, posts);
        this.auth = new AuthService(users, notificationService);
        this.postService = new PostService(posts, users, notificationService, rateLimiter,
                mediaStore,
                new RateLimiter(PostService.VIDEO_UPLOAD_LIMIT,
                        PostService.VIDEO_UPLOAD_WINDOW_MILLIS));
        this.feeds = new FeedService(posts, users);
        this.search = new SearchService(users, posts, feeds);
        this.trending = new TrendingService(posts);
    }

    /**
     * Creates a fresh isolated environment.
     *
     * @return environment
     */
    public static TestEnv create() {
        try {
            return new TestEnv(Files.createTempDirectory("chatter-test-"));
        } catch (IOException e) {
            throw new IllegalStateException("Could not create temp test directory", e);
        }
    }

    /**
     * Registers a user with the given password.
     *
     * @param username username
     * @param password password
     * @return user
     */
    public User register(String username, String password) {
        return auth.register(username, password, null);
    }

    /**
     * Registers a user with a standard strong password.
     *
     * @param username username
     * @return user
     */
    public User register(String username) {
        return register(username, "password123");
    }

    @Override
    public void close() {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // best effort on Windows
                }
            });
        } catch (IOException ignored) {
            // best effort
        }
    }
}
