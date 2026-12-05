package com.chatterstream.model;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A single "chat" (post), which may be a top-level post, a reply, or a repost.
 *
 * <p>A repost is represented by a lightweight wrapper post whose
 * {@code repostOfId} points at the original. The wrapper has no content of its
 * own; the feed renders the original body with a "Reposted by" banner. This
 * keeps like and reply counts attached to the original post.</p>
 *
 * <p>A post may also carry one video and up to four images. Media files live on
 * disk under {@code data/media}; the post stores only safe generated ids and
 * the video metadata needed for playback badges.</p>
 */
public final class Post {

    private final String id;
    private final String authorId;
    private volatile String content;
    private final long createdAt;
    private volatile long editedAt;
    private final String parentId;
    private final String repostOfId;
    private final String videoId;
    private final long videoDurationMs;
    private final long videoSizeBytes;
    private final List<String> imageIds;
    private final Set<String> likedBy = ConcurrentHashMap.newKeySet();

    /**
     * Full constructor for posts without media, kept for compatibility.
     *
     * @param id stable post id
     * @param authorId author user id
     * @param content validated content (empty for reposts)
     * @param createdAt creation timestamp
     * @param editedAt last edit timestamp, or 0 when never edited
     * @param parentId parent post id for replies, or null
     * @param repostOfId original post id for reposts, or null
     */
    public Post(String id, String authorId, String content, long createdAt, long editedAt,
                String parentId, String repostOfId) {
        this(id, authorId, content, createdAt, editedAt, parentId, repostOfId,
                null, 0L, 0L, List.of());
    }

    /**
     * Full constructor used by the repository and by media-aware creation.
     *
     * @param id stable post id
     * @param authorId author user id
     * @param content validated content (empty for reposts or video-only posts)
     * @param createdAt creation timestamp
     * @param editedAt last edit timestamp, or 0 when never edited
     * @param parentId parent post id for replies, or null
     * @param repostOfId original post id for reposts, or null
     * @param videoId generated video id, or null
     * @param videoDurationMs duration in milliseconds, or 0
     * @param videoSizeBytes video size in bytes, or 0
     * @param imageIds generated image ids, at most four
     */
    public Post(String id, String authorId, String content, long createdAt, long editedAt,
                String parentId, String repostOfId, String videoId, long videoDurationMs,
                long videoSizeBytes, List<String> imageIds) {
        this.id = id;
        this.authorId = authorId;
        this.content = content == null ? "" : content;
        this.createdAt = createdAt;
        this.editedAt = editedAt;
        this.parentId = parentId;
        this.repostOfId = repostOfId;
        this.videoId = videoId;
        this.videoDurationMs = Math.max(0L, videoDurationMs);
        this.videoSizeBytes = Math.max(0L, videoSizeBytes);
        this.imageIds = imageIds == null ? List.of() : List.copyOf(imageIds);
    }

    /**
     * Creates a normal post or reply.
     *
     * @param authorId author
     * @param content validated body
     * @param createdAt timestamp
     * @param parentId parent post id, or null
     * @return new post
     */
    public static Post create(String authorId, String content, long createdAt, String parentId) {
        return new Post(UUID.randomUUID().toString(), authorId, content, createdAt, 0L,
                parentId, null);
    }

    /**
     * Creates a media-aware post.
     *
     * @param authorId author
     * @param content validated body, possibly empty for a video-only post
     * @param createdAt timestamp
     * @param parentId parent post id, or null
     * @param videoId generated video id, or null
     * @param videoDurationMs duration in milliseconds
     * @param videoSizeBytes size in bytes
     * @param imageIds generated image ids
     * @return new post
     */
    public static Post createWithMedia(String authorId, String content, long createdAt,
                                       String parentId, String videoId, long videoDurationMs,
                                       long videoSizeBytes, List<String> imageIds) {
        return new Post(UUID.randomUUID().toString(), authorId, content, createdAt, 0L,
                parentId, null, videoId, videoDurationMs, videoSizeBytes, imageIds);
    }

    /**
     * Creates a repost wrapper.
     *
     * @param authorId user performing the repost
     * @param originalId original post id
     * @param createdAt timestamp
     * @return new repost wrapper
     */
    public static Post createRepost(String authorId, String originalId, long createdAt) {
        return new Post(UUID.randomUUID().toString(), authorId, "", createdAt, 0L,
                null, originalId);
    }

    public String id() {
        return id;
    }

    public String authorId() {
        return authorId;
    }

    public String content() {
        return content;
    }

    public long createdAt() {
        return createdAt;
    }

    public long editedAt() {
        return editedAt;
    }

    public String parentId() {
        return parentId;
    }

    public String repostOfId() {
        return repostOfId;
    }

    public String videoId() {
        return videoId;
    }

    public long videoDurationMs() {
        return videoDurationMs;
    }

    public long videoSizeBytes() {
        return videoSizeBytes;
    }

    /**
     * Read-only image id list.
     *
     * @return image ids
     */
    public List<String> imageIds() {
        return Collections.unmodifiableList(imageIds);
    }

    public boolean hasVideo() {
        return videoId != null && !videoId.isBlank();
    }

    public boolean hasImages() {
        return !imageIds.isEmpty();
    }

    public boolean hasMedia() {
        return hasVideo() || hasImages();
    }

    public boolean isReply() {
        return parentId != null;
    }

    public boolean isRepost() {
        return repostOfId != null;
    }

    /**
     * Returns whether the post has been edited.
     *
     * @return true when edited
     */
    public boolean isEdited() {
        return editedAt > 0L;
    }

    /**
     * Applies an edit. Media cannot be swapped by an edit.
     *
     * @param newContent validated content
     * @param timestamp edit time
     */
    public void editTo(String newContent, long timestamp) {
        this.content = newContent;
        this.editedAt = timestamp;
    }

    /**
     * Adds a like by a user.
     *
     * @param userId liker
     */
    public void addLike(String userId) {
        if (userId != null) {
            likedBy.add(userId);
        }
    }

    /**
     * Removes a like by a user.
     *
     * @param userId liker
     */
    public void removeLike(String userId) {
        likedBy.remove(userId);
    }

    /**
     * Returns whether a user liked this post.
     *
     * @param userId user
     * @return true when liked
     */
    public boolean isLikedBy(String userId) {
        return userId != null && likedBy.contains(userId);
    }

    public int likeCount() {
        return likedBy.size();
    }

    /**
     * Read-only view of liker ids for persistence.
     *
     * @return unmodifiable set
     */
    public Set<String> likedByIds() {
        return Collections.unmodifiableSet(likedBy);
    }
}
