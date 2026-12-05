package com.chatterstream.service;

import com.chatterstream.media.MediaStore;
import com.chatterstream.repository.NotificationRepository;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.repository.UserRepository;
import com.chatterstream.web.StaticAssets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Application service container and composition root.
 *
 * <p>Wiring lives here so {@code Main} only selects a data directory, creates
 * the container, starts the HTTP server and prints the banner. Handlers receive
 * this container but are expected to call services only.</p>
 */
public final class AppServices {

    private final Path dataDirectory;
    private final Path seedMediaDirectory;
    private final UserRepository users;
    private final PostRepository posts;
    private final NotificationRepository notifications;

    /** Account and social service. */
    public final AuthService auth;
    /** Post command service. */
    public final PostService postService;
    /** Feed query service. */
    public final FeedService feeds;
    /** Notification service. */
    public final NotificationService notificationService;
    /** Search service. */
    public final SearchService search;
    /** Trending service. */
    public final TrendingService trending;
    /** Uploaded video and image storage. */
    public final MediaStore mediaStore;
    /** Whitelisted static assets (login background). */
    public final StaticAssets staticAssets;

    private AppServices(Path dataDirectory, Path seedMediaDirectory, UserRepository users,
                        PostRepository posts, NotificationRepository notifications,
                        MediaStore mediaStore, StaticAssets staticAssets) {
        this.dataDirectory = dataDirectory;
        this.seedMediaDirectory = seedMediaDirectory;
        this.users = users;
        this.posts = posts;
        this.notifications = notifications;
        this.mediaStore = mediaStore;
        this.staticAssets = staticAssets;
        this.notificationService = new NotificationService(notifications, users, posts);
        this.auth = new AuthService(users, notificationService);
        this.postService = new PostService(posts, users, notificationService,
                new RateLimiter(PostService.POST_LIMIT, PostService.POST_WINDOW_MILLIS),
                mediaStore,
                new RateLimiter(PostService.VIDEO_UPLOAD_LIMIT,
                        PostService.VIDEO_UPLOAD_WINDOW_MILLIS));
        this.feeds = new FeedService(posts, users);
        this.search = new SearchService(users, posts, feeds);
        this.trending = new TrendingService(posts);
    }

    /**
     * Creates the service container using the project's default asset folders.
     *
     * @param dataDirectory directory for TSV data and media
     * @return wired container
     */
    public static AppServices create(Path dataDirectory) {
        return create(dataDirectory, Paths.get("assets"), Paths.get("seed-media"));
    }

    /**
     * Creates the service container with explicit asset locations.
     *
     * @param dataDirectory directory for users.tsv, posts.tsv, notifications.tsv and media
     * @param assetsDirectory directory containing login-bg.png
     * @param seedMediaDirectory directory containing bundled seed media
     * @return wired container
     */
    public static AppServices create(Path dataDirectory, Path assetsDirectory,
                                     Path seedMediaDirectory) {
        try {
            Files.createDirectories(dataDirectory);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create data directory " + dataDirectory, e);
        }
        Path normalised = dataDirectory.toAbsolutePath();
        UserRepository users = new UserRepository(normalised.resolve("users.tsv"));
        PostRepository posts = new PostRepository(normalised.resolve("posts.tsv"));
        NotificationRepository notifications =
                new NotificationRepository(normalised.resolve("notifications.tsv"));
        MediaStore mediaStore = new MediaStore(normalised);
        StaticAssets staticAssets = new StaticAssets(assetsDirectory);
        return new AppServices(normalised, seedMediaDirectory, users, posts, notifications,
                mediaStore, staticAssets);
    }

    /**
     * Data directory path.
     *
     * @return absolute data directory
     */
    public Path dataDirectory() {
        return dataDirectory;
    }

    /**
     * Directory searched for bundled seed videos and images.
     *
     * @return seed media directory
     */
    public Path seedMediaDirectory() {
        return seedMediaDirectory;
    }

    /**
     * Removes every user, post, notification and media file. Used only when the
     * versioned demo seed must replace an older seed.
     */
    public void resetDemoData() {
        posts.clear();
        users.clear();
        notifications.clear();
        mediaStore.clear();
    }

    /**
     * User repository, exposed for diagnostics only.
     *
     * @return repository
     */
    public UserRepository userRepository() {
        return users;
    }

    /**
     * Post repository, exposed for diagnostics only.
     *
     * @return repository
     */
    public PostRepository postRepository() {
        return posts;
    }

    /**
     * Notification repository, exposed for diagnostics only.
     *
     * @return repository
     */
    public NotificationRepository notificationRepository() {
        return notifications;
    }
}
