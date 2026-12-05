package com.chatterstream.service;

import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.repository.UserRepository;
import com.chatterstream.util.HashtagParser;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Read-side queries for global, following, profile, tag and thread feeds.
 *
 * <p>Feeds return {@link FeedItem} view models so the HTML renderer never has
 * to resolve a repost wrapper, author or reply target itself. Pagination is
 * fixed at ten items per page. Repost wrappers include the original post for
 * display while keeping counts on the original.</p>
 */
public final class FeedService {

    /** Items per page, shared by every paginated feed. */
    public static final int PAGE_SIZE = 10;
    /** The reels player shows five videos per page for scroll snapping. */
    public static final int REELS_PAGE_SIZE = 5;

    private final PostRepository posts;
    private final UserRepository users;

    /**
     * Creates the service.
     *
     * @param posts post repository
     * @param users user repository
     */
    public FeedService(PostRepository posts, UserRepository users) {
        this.posts = posts;
        this.users = users;
    }

    /**
     * A render-ready feed entry.
     *
     * @param post raw wrapper or post
     * @param display post whose body is shown (original for reposts)
     * @param author author of the displayed body
     * @param reposter user who reposted, or {@code null}
     * @param replyToUsername parent author username, or {@code null}
     * @param likeCount likes on the displayed post
     * @param replyCount direct replies to the displayed post
     * @param repostCount reposts of the displayed post
     * @param likedByViewer whether the current viewer liked it
     * @param canEdit whether the viewer owns and can edit the raw post
     * @param canDelete whether the viewer owns and can delete the raw post
     * @param canRepost whether the viewer may repost the displayed post
     * @param alreadyReposted whether the viewer already reposted it
     */
    public record FeedItem(Post post, Post display, User author, User reposter,
                           String replyToUsername, int likeCount, int replyCount,
                           int repostCount, boolean likedByViewer, boolean canEdit,
                           boolean canDelete, boolean canRepost, boolean alreadyReposted) {

        /**
         * The id used by like and reply actions (the displayed post).
         *
         * @return action target id
         */
        public String actionId() {
            return display.id();
        }
    }

    /**
     * One page of feed items.
     *
     * @param items entries
     * @param page current safe page number
     * @param totalPages total pages, at least one
     * @param totalItems total matching items
     */
    public record FeedPage(List<FeedItem> items, int page, int totalPages, long totalItems) {

        public boolean hasPrevious() {
            return page > 1;
        }

        public boolean hasNext() {
            return page < totalPages;
        }

        public boolean isEmpty() {
            return items.isEmpty();
        }
    }

    /**
     * Global newest-first feed.
     *
     * @param page requested page, one-based
     * @param viewerId current user id or {@code null}
     * @return page
     */
    public FeedPage global(int page, String viewerId) {
        return paginate(posts.all(), page, viewerId);
    }

    /**
     * Feed containing the viewer's posts and posts by accounts they follow.
     *
     * @param userId viewer
     * @param page requested page
     * @return page
     */
    public FeedPage following(String userId, int page) {
        User viewer = users.findById(userId).orElse(null);
        if (viewer == null) {
            return new FeedPage(List.of(), 1, 1, 0);
        }
        Set<String> allowed = new HashSet<>(viewer.followingIds());
        allowed.add(viewer.id());
        List<Post> filtered = new ArrayList<>();
        for (Post post : posts.all()) {
            if (allowed.contains(post.authorId())) {
                filtered.add(post);
            }
        }
        return paginate(filtered, page, userId);
    }

    /**
     * Profile feed for a username.
     *
     * @param username profile username
     * @param page requested page
     * @param viewerId viewer or {@code null}
     * @return page, or empty when the user does not exist
     */
    public Optional<FeedPage> profile(String username, int page, String viewerId) {
        Optional<User> user = users.findByUsername(username);
        if (user.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(paginate(posts.byAuthor(user.get().id()), page, viewerId));
    }

    /**
     * Profile feed restricted to posts with a video.
     *
     * @param username profile username
     * @param page requested page
     * @param viewerId viewer or {@code null}
     * @return page, or empty when the user does not exist
     */
    public Optional<FeedPage> profileVideos(String username, int page, String viewerId) {
        Optional<User> user = users.findByUsername(username);
        if (user.isEmpty()) {
            return Optional.empty();
        }
        List<Post> filtered = new ArrayList<>();
        for (Post post : posts.byAuthor(user.get().id())) {
            if (post.hasVideo() && !post.isRepost()) {
                filtered.add(post);
            }
        }
        return Optional.of(paginate(filtered, page, PAGE_SIZE, viewerId));
    }

    /**
     * Reels feed: posts with a video, five per page, newest first.
     *
     * @param page requested page
     * @param viewerId viewer or {@code null}
     * @return page
     */
    public FeedPage reels(int page, String viewerId) {
        List<Post> videos = new ArrayList<>();
        for (Post post : posts.all()) {
            if (post.hasVideo() && !post.isRepost() && displayOf(post) != null) {
                videos.add(post);
            }
        }
        return paginate(videos, page, REELS_PAGE_SIZE, viewerId);
    }

    /**
     * Photo feed: posts with at least one image, newest first.
     *
     * @param page requested page
     * @param viewerId viewer or {@code null}
     * @return page
     */
    public FeedPage photos(int page, String viewerId) {
        List<Post> images = new ArrayList<>();
        for (Post post : posts.all()) {
            if (post.hasImages() && !post.isRepost() && displayOf(post) != null) {
                images.add(post);
            }
        }
        return paginate(images, page, PAGE_SIZE, viewerId);
    }

    /**
     * Tag feed, newest first.
     *
     * @param tag lower-case tag without {@code #}
     * @param page requested page
     * @param viewerId viewer or {@code null}
     * @return page
     */
    public FeedPage tag(String tag, int page, String viewerId) {
        List<Post> matching = new ArrayList<>();
        for (Post post : posts.all()) {
            Post display = displayOf(post);
            if (display == null || display.isRepost()) {
                continue;
            }
            if (HashtagParser.extractHashtags(display.content()).contains(tag)) {
                matching.add(post);
            }
        }
        return paginate(matching, page, viewerId);
    }

    /**
     * Builds a conversation view: the root post plus all nested replies in
     * chronological order.
     *
     * @param postId any post in the conversation, including a repost wrapper
     * @param viewerId viewer or {@code null}
     * @return conversation, empty when the post does not exist
     */
    public List<FeedItem> thread(String postId, String viewerId) {
        Post selected = posts.findById(postId).orElse(null);
        if (selected == null) {
            return List.of();
        }
        if (selected.isRepost()) {
            selected = posts.findById(selected.repostOfId()).orElse(null);
            if (selected == null) {
                return List.of();
            }
        }
        Post root = selected;
        Set<String> seenRoots = new HashSet<>();
        while (root.parentId() != null && seenRoots.add(root.id())) {
            Post parent = posts.findById(root.parentId()).orElse(null);
            if (parent == null) {
                break;
            }
            root = parent;
        }
        List<Post> conversation = new ArrayList<>();
        Deque<Post> queue = new ArrayDeque<>();
        queue.add(root);
        Set<String> visited = new HashSet<>();
        visited.add(root.id());
        while (!queue.isEmpty()) {
            Post current = queue.removeFirst();
            conversation.add(current);
            for (Post candidate : posts.all()) {
                if (current.id().equals(candidate.parentId()) && !candidate.isRepost()
                        && visited.add(candidate.id())) {
                    queue.addLast(candidate);
                }
            }
        }
        conversation.sort(Comparator.comparingLong(Post::createdAt)
                .thenComparing(Post::id));
        List<FeedItem> items = new ArrayList<>();
        for (Post post : conversation) {
            FeedItem item = buildItem(post, viewerId);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    /**
     * Builds one render-ready item.
     *
     * @param post raw post or repost wrapper
     * @param viewerId viewer or {@code null}
     * @return item, or {@code null} when references are missing
     */
    public FeedItem buildItem(Post post, String viewerId) {
        Post display = displayOf(post);
        if (display == null) {
            return null;
        }
        Optional<User> author = users.findById(display.authorId());
        if (author.isEmpty()) {
            return null;
        }
        User reposter = post.isRepost()
                ? users.findById(post.authorId()).orElse(null)
                : null;
        if (post.isRepost() && reposter == null) {
            return null;
        }
        String replyTo = null;
        if (display.parentId() != null) {
            replyTo = posts.findById(display.parentId())
                    .flatMap(parent -> users.findById(parent.authorId()))
                    .map(User::username)
                    .orElse(null);
        }
        boolean own = viewerId != null && viewerId.equals(post.authorId());
        boolean already = viewerId != null
                && posts.findRepost(viewerId, display.id()).isPresent();
        return new FeedItem(
                post,
                display,
                author.get(),
                reposter,
                replyTo,
                display.likeCount(),
                posts.countReplies(display.id()),
                posts.countReposts(display.id()),
                viewerId != null && display.isLikedBy(viewerId),
                own && !post.isRepost(),
                own,
                viewerId != null && !viewerId.equals(display.authorId()),
                already);
    }

    /**
     * Suggests up to {@code limit} accounts the viewer does not follow.
     *
     * @param viewerId viewer
     * @param limit maximum suggestions
     * @return suggested users, most followed first
     */
    public List<User> suggestUsers(String viewerId, int limit) {
        User viewer = users.findById(viewerId).orElse(null);
        if (viewer == null) {
            return List.of();
        }
        List<User> candidates = new ArrayList<>();
        for (User user : users.all()) {
            if (!user.id().equals(viewer.id()) && !viewer.isFollowing(user.id())) {
                candidates.add(user);
            }
        }
        candidates.sort(Comparator.comparingInt(User::followerCount).reversed()
                .thenComparing(User::username));
        return candidates.size() > limit
                ? new ArrayList<>(candidates.subList(0, limit))
                : candidates;
    }

    /**
     * Returns a user's follower and following counts.
     *
     * @param user user
     * @return two-element array: followers, following
     */
    public int[] socialCounts(User user) {
        return new int[]{user.followerCount(), user.followingCount()};
    }

    private FeedPage paginate(List<Post> source, int requestedPage, String viewerId) {
        return paginate(source, requestedPage, PAGE_SIZE, viewerId);
    }

    private FeedPage paginate(List<Post> source, int requestedPage, int pageSize,
                              String viewerId) {
        List<Post> renderable = new ArrayList<>();
        for (Post post : source) {
            if (displayOf(post) != null) {
                renderable.add(post);
            }
        }
        renderable.sort(Comparator.comparingLong(Post::createdAt).reversed()
                .thenComparing(Post::id, Comparator.reverseOrder()));

        int totalPages = Math.max(1, (renderable.size() + pageSize - 1) / pageSize);
        int page = Math.min(Math.max(1, requestedPage), totalPages);
        int from = Math.min((page - 1) * pageSize, renderable.size());
        int to = Math.min(from + pageSize, renderable.size());
        List<FeedItem> items = new ArrayList<>();
        for (Post post : renderable.subList(from, to)) {
            FeedItem item = buildItem(post, viewerId);
            if (item != null) {
                items.add(item);
            }
        }
        return new FeedPage(items, page, totalPages, renderable.size());
    }

    private Post displayOf(Post post) {
        if (post == null) {
            return null;
        }
        if (!post.isRepost()) {
            return post;
        }
        return posts.findById(post.repostOfId()).orElse(null);
    }
}
