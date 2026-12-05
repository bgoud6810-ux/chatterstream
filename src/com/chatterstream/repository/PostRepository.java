package com.chatterstream.repository;

import com.chatterstream.model.Post;
import com.chatterstream.util.FileStore;
import com.chatterstream.util.Tsv;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Thread-safe in-memory post store backed by an atomically rewritten TSV file.
 *
 * <p>File layout (one post per line, tab separated):</p>
 * <pre>
 * id  authorId  content  createdAt  editedAt  parentId  repostOfId  likedByIds
 *     videoId  videoDurationMs  videoSizeBytes  imageIds
 * </pre>
 * <p>Older eight-column files are still read; the four media columns default to
 * empty values. Image ids are comma separated.</p>
 * <p>All mutations are {@code synchronized} and persist immediately. Deleting a
 * post also deletes its replies and repost wrappers so the store never keeps
 * dangling references.</p>
 */
public final class PostRepository {

    private final Path file;
    private final Map<String, Post> byId = new LinkedHashMap<>();

    /**
     * Loads posts from disk.
     *
     * @param file TSV file path
     */
    public PostRepository(Path file) {
        this.file = file;
        load();
    }

    /**
     * Adds a post and persists.
     *
     * @param post new post
     */
    public synchronized void add(Post post) {
        byId.put(post.id(), post);
        save();
    }

    /**
     * Finds a post by id.
     *
     * @param id post id
     * @return optional post
     */
    public synchronized Optional<Post> findById(String id) {
        return Optional.ofNullable(id == null ? null : byId.get(id));
    }

    /**
     * Returns every post in creation order.
     *
     * @return copy of the list
     */
    public synchronized List<Post> all() {
        return new ArrayList<>(byId.values());
    }

    /**
     * Returns posts authored by a user.
     *
     * @param authorId author id
     * @return posts in creation order
     */
    public synchronized List<Post> byAuthor(String authorId) {
        List<Post> result = new ArrayList<>();
        for (Post post : byId.values()) {
            if (post.authorId().equals(authorId)) {
                result.add(post);
            }
        }
        return result;
    }

    /**
     * Counts direct replies to a post.
     *
     * @param postId post id
     * @return number of direct replies
     */
    public synchronized int countReplies(String postId) {
        int count = 0;
        for (Post post : byId.values()) {
            if (postId.equals(post.parentId())) {
                count++;
            }
        }
        return count;
    }

    /**
     * Counts repost wrappers pointing at a post.
     *
     * @param postId original post id
     * @return number of reposts
     */
    public synchronized int countReposts(String postId) {
        int count = 0;
        for (Post post : byId.values()) {
            if (postId.equals(post.repostOfId())) {
                count++;
            }
        }
        return count;
    }

    /**
     * Finds an existing repost by a user for a given original.
     *
     * @param userId reposting user
     * @param originalId original post
     * @return optional repost wrapper
     */
    public synchronized Optional<Post> findRepost(String userId, String originalId) {
        for (Post post : byId.values()) {
            if (userId.equals(post.authorId()) && originalId.equals(post.repostOfId())) {
                return Optional.of(post);
            }
        }
        return Optional.empty();
    }

    /**
     * Toggles a like and persists the new state.
     *
     * @param postId post id
     * @param userId liker
     * @return true when the post is now liked, false when the like was removed
     */
    public synchronized boolean toggleLike(String postId, String userId) {
        Post post = byId.get(postId);
        if (post == null) {
            return false;
        }
        if (post.isLikedBy(userId)) {
            post.removeLike(userId);
            save();
            return false;
        }
        post.addLike(userId);
        save();
        return true;
    }

    /**
     * Edits post content and persists.
     *
     * @param postId post id
     * @param content validated content
     * @param timestamp edit time
     * @return true when the post exists
     */
    public synchronized boolean edit(String postId, String content, long timestamp) {
        Post post = byId.get(postId);
        if (post == null) {
            return false;
        }
        post.editTo(content, timestamp);
        save();
        return true;
    }

    /**
     * Deletes a post, its replies and all repost wrappers of the removed posts.
     *
     * @param postId root post id
     * @return number of removed posts
     */
    public synchronized int deleteCascade(String postId) {
        if (!byId.containsKey(postId)) {
            return 0;
        }
        Set<String> removed = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        removed.add(postId);
        queue.add(postId);
        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            for (Post post : byId.values()) {
                boolean child = current.equals(post.parentId());
                boolean repost = current.equals(post.repostOfId());
                if ((child || repost) && removed.add(post.id())) {
                    queue.add(post.id());
                }
            }
        }
        for (String id : removed) {
            byId.remove(id);
        }
        save();
        return removed.size();
    }

    /**
     * Finds a post that carries a given image id.
     *
     * @param imageId generated image id
     * @return optional post
     */
    public synchronized Optional<Post> findByImageId(String imageId) {
        if (imageId == null) {
            return Optional.empty();
        }
        for (Post post : byId.values()) {
            if (post.imageIds().contains(imageId)) {
                return Optional.of(post);
            }
        }
        return Optional.empty();
    }

    /**
     * Returns all posts that contain a video, newest first.
     *
     * @return video posts
     */
    public synchronized List<Post> withVideo() {
        List<Post> result = new ArrayList<>();
        for (Post post : byId.values()) {
            if (post.hasVideo() && !post.isRepost()) {
                result.add(post);
            }
        }
        return result;
    }

    /**
     * Returns all posts that contain at least one image, newest first.
     *
     * @return image posts
     */
    public synchronized List<Post> withImages() {
        List<Post> result = new ArrayList<>();
        for (Post post : byId.values()) {
            if (post.hasImages() && !post.isRepost()) {
                result.add(post);
            }
        }
        return result;
    }

    /**
     * Removes every post and persists the empty store.
     */
    public synchronized void clear() {
        byId.clear();
        save();
    }

    /**
     * Persists all posts atomically.
     */
    public synchronized void save() {
        List<String> lines = new ArrayList<>();
        lines.add("# Chatter Stream posts v2");
        for (Post post : byId.values()) {
            lines.add(String.join("\t",
                    Tsv.escape(post.id()),
                    Tsv.escape(post.authorId()),
                    Tsv.escape(post.content()),
                    Long.toString(post.createdAt()),
                    Long.toString(post.editedAt()),
                    Tsv.escape(post.parentId() == null ? "" : post.parentId()),
                    Tsv.escape(post.repostOfId() == null ? "" : post.repostOfId()),
                    String.join(",", post.likedByIds()),
                    Tsv.escape(post.videoId() == null ? "" : post.videoId()),
                    Long.toString(post.videoDurationMs()),
                    Long.toString(post.videoSizeBytes()),
                    String.join(",", post.imageIds())));
        }
        try {
            FileStore.writeLines(file, lines);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save posts to " + file, e);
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
                if (parts.length != 8 && parts.length != 12) {
                    continue;
                }
                String parentId = Tsv.unescape(parts[5]);
                String repostOfId = Tsv.unescape(parts[6]);
                String videoId = parts.length == 12 ? Tsv.unescape(parts[8]) : "";
                long videoDuration = parts.length == 12 ? parseLong(parts[9]) : 0L;
                long videoSize = parts.length == 12 ? parseLong(parts[10]) : 0L;
                List<String> imageIds = new ArrayList<>();
                if (parts.length == 12 && !parts[11].isEmpty()) {
                    for (String imageId : parts[11].split(",")) {
                        if (!imageId.isBlank()) {
                            imageIds.add(imageId);
                        }
                    }
                }
                Post post = new Post(
                        Tsv.unescape(parts[0]),
                        Tsv.unescape(parts[1]),
                        Tsv.unescape(parts[2]),
                        parseLong(parts[3]),
                        parseLong(parts[4]),
                        parentId.isEmpty() ? null : parentId,
                        repostOfId.isEmpty() ? null : repostOfId,
                        videoId.isEmpty() ? null : videoId,
                        videoDuration,
                        videoSize,
                        imageIds);
                if (!parts[7].isEmpty()) {
                    for (String userId : parts[7].split(",")) {
                        if (!userId.isBlank()) {
                            post.addLike(userId);
                        }
                    }
                }
                byId.put(post.id(), post);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not load posts from " + file, e);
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
