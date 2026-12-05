package com.chatterstream.service;

import com.chatterstream.exception.ValidationException;
import com.chatterstream.media.MediaStore;
import com.chatterstream.model.Notification;
import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.repository.UserRepository;
import com.chatterstream.util.HashtagParser;
import com.chatterstream.util.Validator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Business rules for creating, editing, deleting, liking and reposting chats.
 *
 * <p>Responsibilities kept here (not in handlers):</p>
 * <ul>
 *   <li>280-character and blank-content validation,</li>
 *   <li>ownership checks for edit and delete,</li>
 *   <li>the 20-posts-per-10-minutes rate limit,</li>
 *   <li>reply and mention notifications,</li>
 *   <li>cascade deletion of replies and reposts.</li>
 * </ul>
 */
public final class PostService {

    /** Allowed posts per user inside the rate-limit window. */
    public static final int POST_LIMIT = 20;
    /** Rate-limit window: ten minutes. */
    public static final long POST_WINDOW_MILLIS = 10 * 60 * 1000L;
    /** Allowed video uploads per user inside the upload window. */
    public static final int VIDEO_UPLOAD_LIMIT = 5;
    /** Video upload rate-limit window: ten minutes. */
    public static final long VIDEO_UPLOAD_WINDOW_MILLIS = 10 * 60 * 1000L;

    private final PostRepository posts;
    private final UserRepository users;
    private final NotificationService notifications;
    private final RateLimiter rateLimiter;
    private final MediaStore media;
    private final RateLimiter uploadLimiter;
    private final AtomicLong lastTimestamp = new AtomicLong(0L);

    /**
     * Creates the service with the production rate limit and no media store.
     * Retained for callers that only exercise text posts.
     *
     * @param posts post repository
     * @param users user repository
     * @param notifications notification service
     * @param rateLimiter rate limiter
     */
    public PostService(PostRepository posts, UserRepository users,
                       NotificationService notifications, RateLimiter rateLimiter) {
        this(posts, users, notifications, rateLimiter, null,
                new RateLimiter(VIDEO_UPLOAD_LIMIT, VIDEO_UPLOAD_WINDOW_MILLIS));
    }

    /**
     * Creates the service with media deletion and upload limiting.
     *
     * @param posts post repository
     * @param users user repository
     * @param notifications notification service
     * @param rateLimiter post rate limiter
     * @param media media store, or {@code null} in text-only tests
     * @param uploadLimiter video upload limiter
     */
    public PostService(PostRepository posts, UserRepository users,
                       NotificationService notifications, RateLimiter rateLimiter,
                       MediaStore media, RateLimiter uploadLimiter) {
        this.posts = posts;
        this.users = users;
        this.notifications = notifications;
        this.rateLimiter = rateLimiter;
        this.media = media;
        this.uploadLimiter = uploadLimiter;
    }

    /**
     * Creates a top-level post or reply for a logged-in user.
     *
     * @param authorId author id
     * @param rawContent raw content
     * @param parentId parent post id, or {@code null}
     * @return created post
     * @throws ValidationException on invalid input or rate limiting
     */
    public Post create(String authorId, String rawContent, String parentId) {
        users.findById(authorId).orElseThrow(() -> new ValidationException("Please log in."));
        String content = Validator.requirePostContent(rawContent);
        String resolvedParent = resolveParentId(parentId);
        if (!rateLimiter.tryAcquire(authorId)) {
            throw new ValidationException("You are posting too fast. Please wait a few minutes.");
        }
        return persist(authorId, content, resolvedParent, null, nextTimestamp());
    }

    /**
     * Creates a post that may carry one video and up to four images. Content
     * may be empty only when media is attached, so video-only posts work while
     * ordinary empty chats are still rejected.
     *
     * @param authorId author
     * @param rawContent raw text, possibly empty for a video-only post
     * @param parentId parent post id or {@code null}
     * @param videoId generated video id or {@code null}
     * @param videoDurationMs duration in milliseconds
     * @param videoSizeBytes video size in bytes
     * @param imageIds generated image ids
     * @return created post
     */
    public Post createWithMedia(String authorId, String rawContent, String parentId,
                                String videoId, long videoDurationMs, long videoSizeBytes,
                                List<String> imageIds) {
        users.findById(authorId).orElseThrow(() -> new ValidationException("Please log in."));
        List<String> images = imageIds == null ? List.of() : List.copyOf(imageIds);
        if (images.size() > MediaStore.MAX_IMAGES) {
            throw new ValidationException("You can attach up to four photos.");
        }
        String video = videoId == null || videoId.isBlank() ? null : videoId;
        if (video != null) {
            if (!MediaStore.safeId(video)) {
                throw new ValidationException("That video id is not valid.");
            }
            if (!uploadLimiter.tryAcquire(authorId)) {
                throw new ValidationException(
                        "You can upload at most five videos every ten minutes.");
            }
        }
        for (String imageId : images) {
            if (!MediaStore.safeId(imageId)) {
                throw new ValidationException("That photo id is not valid.");
            }
        }
        String content;
        if (rawContent == null || rawContent.trim().isEmpty()) {
            if (video == null && images.isEmpty()) {
                throw new ValidationException("A chat cannot be empty.");
            }
            content = "";
        } else {
            content = Validator.requirePostContent(rawContent);
        }
        String resolvedParent = resolveParentId(parentId);
        if (!rateLimiter.tryAcquire(authorId)) {
            throw new ValidationException("You are posting too fast. Please wait a few minutes.");
        }
        return persist(authorId, content, resolvedParent, null, nextTimestamp(),
                video, videoDurationMs, videoSizeBytes, images);
    }

    /**
     * Creates seeded content without consuming the rate limit. Used only by the
     * first-run demo data loader.
     *
     * @param authorId author
     * @param content content
     * @param parentId parent post id or {@code null}
     * @param createdAt backdated creation time
     * @return created post
     */
    public Post seedPost(String authorId, String content, String parentId, long createdAt) {
        String valid = Validator.requirePostContent(content);
        String resolvedParent = resolveParentId(parentId);
        return persist(authorId, valid, resolvedParent, null, createdAt);
    }

    /**
     * Creates a seeded post with media, bypassing rate limits.
     *
     * @param authorId author
     * @param content content, may be empty for video-only
     * @param parentId parent or {@code null}
     * @param createdAt backdated time
     * @param videoId video id or {@code null}
     * @param videoDurationMs duration
     * @param videoSizeBytes size
     * @param imageIds image ids
     * @return created post
     */
    public Post seedPostWithMedia(String authorId, String content, String parentId, long createdAt,
                                  String videoId, long videoDurationMs, long videoSizeBytes,
                                  List<String> imageIds) {
        String valid = content == null ? "" : content.trim();
        if (valid.isEmpty() && (videoId == null || videoId.isBlank())
                && (imageIds == null || imageIds.isEmpty())) {
            throw new ValidationException("A seeded chat cannot be empty.");
        }
        if (!valid.isEmpty()) {
            valid = Validator.requirePostContent(valid);
        }
        String resolvedParent = resolveParentId(parentId);
        return persist(authorId, valid, resolvedParent, null, createdAt,
                videoId == null || videoId.isBlank() ? null : videoId,
                videoDurationMs, videoSizeBytes,
                imageIds == null ? List.of() : imageIds);
    }

    /**
     * Creates a seeded repost wrapper without consuming the rate limit.
     *
     * @param authorId reposting user
     * @param originalId original post
     * @param createdAt backdated time
     * @return repost wrapper
     */
    public Post seedRepost(String authorId, String originalId, long createdAt) {
        Post original = require(originalId);
        if (original.isRepost()) {
            original = require(original.repostOfId());
        }
        Post repost = Post.createRepost(authorId, original.id(), createdAt);
        posts.add(repost);
        return repost;
    }

    /**
     * Edits a post owned by the user.
     *
     * @param userId editor
     * @param postId post id
     * @param rawContent new content
     * @return updated post
     */
    public Post edit(String userId, String postId, String rawContent) {
        Post post = requireOwned(userId, postId);
        if (post.isRepost()) {
            throw new ValidationException("A repost has no text to edit.");
        }
        String content;
        if (rawContent == null || rawContent.trim().isEmpty()) {
            if (!post.hasMedia()) {
                throw new ValidationException("A chat cannot be empty.");
            }
            content = "";
        } else {
            content = Validator.requirePostContent(rawContent);
        }
        posts.edit(postId, content, System.currentTimeMillis());
        return require(postId);
    }

    /**
     * Deletes a post the user owns, including its replies and reposts.
     *
     * @param userId owner
     * @param postId post id
     * @return number of deleted posts
     */
    public int delete(String userId, String postId) {
        requireOwned(userId, postId);
        List<Post> cascade = cascadeOf(postId);
        int removed = posts.deleteCascade(postId);
        if (media != null) {
            for (Post post : cascade) {
                media.deleteAll(post.videoId(), post.imageIds());
            }
        }
        return removed;
    }

    /**
     * Toggles a like. Liking notifies the original author.
     *
     * @param userId liker
     * @param postId post or repost wrapper id
     * @return true when the post is now liked
     */
    public boolean toggleLike(String userId, String postId) {
        Post post = require(postId);
        if (post.isRepost()) {
            post = require(post.repostOfId());
        }
        boolean liked = posts.toggleLike(post.id(), userId);
        if (liked) {
            notifications.notify(post.authorId(), userId, Notification.Type.LIKE, post.id());
        }
        return liked;
    }

    /**
     * Reposts another user's post. Duplicate reposts are rejected.
     *
     * @param userId reposting user
     * @param postId original post or repost wrapper id
     * @return repost wrapper
     */
    public Post repost(String userId, String postId) {
        Post original = require(postId);
        if (original.isRepost()) {
            original = require(original.repostOfId());
        }
        if (original.authorId().equals(userId)) {
            throw new ValidationException("You cannot repost your own chat.");
        }
        if (posts.findRepost(userId, original.id()).isPresent()) {
            throw new ValidationException("You already reposted this chat.");
        }
        if (!rateLimiter.tryAcquire(userId)) {
            throw new ValidationException("You are posting too fast. Please wait a few minutes.");
        }
        Post repost = Post.createRepost(userId, original.id(), nextTimestamp());
        posts.add(repost);
        return repost;
    }

    /**
     * Finds a post without throwing.
     *
     * @param postId post id
     * @return optional post
     */
    public Optional<Post> find(String postId) {
        return posts.findById(postId);
    }

    /**
     * Resolves a post, throwing a friendly validation error when missing.
     *
     * @param postId post id
     * @return post
     */
    public Post require(String postId) {
        return posts.findById(postId)
                .orElseThrow(() -> new ValidationException("That chat no longer exists."));
    }

    /**
     * Counts posts authored by a user, including replies and reposts.
     *
     * @param userId author
     * @return authored count
     */
    public int countByAuthor(String userId) {
        return posts.byAuthor(userId).size();
    }

    private Post persist(String authorId, String content, String parentId,
                         String repostOfId, long createdAt) {
        return persist(authorId, content, parentId, repostOfId, createdAt,
                null, 0L, 0L, List.of());
    }

    private Post persist(String authorId, String content, String parentId,
                         String repostOfId, long createdAt, String videoId,
                         long videoDurationMs, long videoSizeBytes, List<String> imageIds) {
        Post post = new Post(java.util.UUID.randomUUID().toString(), authorId, content,
                createdAt, 0L, parentId, repostOfId, videoId, videoDurationMs,
                videoSizeBytes, imageIds);
        posts.add(post);

        if (parentId != null) {
            Post parent = posts.findById(parentId).orElse(null);
            if (parent != null) {
                notifications.notify(parent.authorId(), authorId,
                        Notification.Type.REPLY, post.id());
                notifyMentions(authorId, content, post.id(), parent.authorId());
            } else {
                notifyMentions(authorId, content, post.id(), null);
            }
        } else {
            notifyMentions(authorId, content, post.id(), null);
        }
        return post;
    }

    private void notifyMentions(String authorId, String content, String postId,
                                String alreadyNotified) {
        Set<String> mentions = HashtagParser.extractMentions(content);
        for (String name : mentions) {
            User mentioned = users.findByUsername(name).orElse(null);
            if (mentioned == null) {
                continue;
            }
            if (mentioned.id().equals(authorId) || mentioned.id().equals(alreadyNotified)) {
                continue;
            }
            notifications.notify(mentioned.id(), authorId, Notification.Type.MENTION, postId);
        }
    }

    private String resolveParentId(String parentId) {
        if (parentId == null || parentId.isBlank()) {
            return null;
        }
        Post parent = require(parentId.trim());
        if (parent.isRepost()) {
            return require(parent.repostOfId()).id();
        }
        return parent.id();
    }

    /**
     * Resolves a post the user is allowed to edit.
     *
     * @param userId editor
     * @param postId post id
     * @return editable post
     */
    public Post requireEditable(String userId, String postId) {
        Post post = requireOwned(userId, postId);
        if (post.isRepost()) {
            throw new ValidationException("A repost has no text to edit.");
        }
        return post;
    }

    private Post requireOwned(String userId, String postId) {
        Post post = require(postId);
        if (!post.authorId().equals(userId)) {
            throw new ValidationException("You can only change your own chats.");
        }
        return post;
    }

    private List<Post> cascadeOf(String postId) {
        List<Post> all = posts.all();
        List<Post> result = new ArrayList<>();
        Set<String> removed = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        if (posts.findById(postId).isEmpty()) {
            return result;
        }
        removed.add(postId);
        queue.add(postId);
        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            for (Post post : all) {
                boolean child = current.equals(post.parentId());
                boolean repost = current.equals(post.repostOfId());
                if ((child || repost) && removed.add(post.id())) {
                    queue.add(post.id());
                }
            }
        }
        for (Post post : all) {
            if (removed.contains(post.id())) {
                result.add(post);
            }
        }
        return result;
    }

    /**
     * Clears the video-upload history for a user. Exposed for tests.
     *
     * @param userId user id
     */
    public void resetUploadLimit(String userId) {
        uploadLimiter.reset(userId);
    }

    private long nextTimestamp() {
        return lastTimestamp.updateAndGet(previous ->
                Math.max(System.currentTimeMillis(), previous + 1L));
    }
}
