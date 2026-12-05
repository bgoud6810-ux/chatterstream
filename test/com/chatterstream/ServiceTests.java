package com.chatterstream;

import com.chatterstream.exception.AuthException;
import com.chatterstream.exception.ValidationException;
import com.chatterstream.model.Notification;
import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.service.FeedService;
import com.chatterstream.service.NotificationService;
import com.chatterstream.service.SearchService;
import com.chatterstream.service.TrendingService;
import java.util.List;

/**
 * Service-layer tests covering accounts, posts, feeds, social features,
 * notifications, search, trending and rate limiting.
 */
public final class ServiceTests {

    private ServiceTests() {
        // suite
    }

    /**
     * Runs the service tests.
     *
     * @param t runner
     */
    public static void run(TestRunner t) {
        t.test("Register and login with a hashed password", () -> {
            try (TestEnv env = TestEnv.create()) {
                User user = env.register("Alice_1", "secret1");
                User loggedIn = env.auth.login("alice_1", "secret1");
                t.assertEquals(user.id(), loggedIn.id());
                t.assertNotEquals("secret1", user.passwordHash());
                t.assertThrows(AuthException.class,
                        () -> env.auth.login("alice_1", "wrongpass"));
            }
        });

        t.test("Duplicate usernames are rejected case-insensitively", () -> {
            try (TestEnv env = TestEnv.create()) {
                env.register("Alice_1", "secret1");
                ValidationException error = t.assertThrows(ValidationException.class,
                        () -> env.register("ALICE_1", "secret2"));
                t.assertContains(error.getMessage(), "already taken");
            }
        });

        t.test("Login failures use one generic message", () -> {
            try (TestEnv env = TestEnv.create()) {
                env.register("alice", "secret1");
                AuthException error = t.assertThrows(AuthException.class,
                        () -> env.auth.login("nobody", "whatever"));
                t.assertEquals("Invalid username or password.", error.getMessage());
            }
        });

        t.test("Create post stores the author and content", () -> {
            try (TestEnv env = TestEnv.create()) {
                User user = env.register("alice");
                Post post = env.postService.create(user.id(), "  Hello Chatter  ", null);
                t.assertEquals(user.id(), post.authorId());
                t.assertEquals("Hello Chatter", post.content());
                t.assertEquals(1, env.posts.all().size());
            }
        });

        t.test("Replies set parentId and render in a thread", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post root = env.postService.create(alice.id(), "Root chat", null);
                Post reply = env.postService.create(bob.id(), "A reply", root.id());
                t.assertEquals(root.id(), reply.parentId());
                List<FeedService.FeedItem> thread = env.feeds.thread(root.id(), bob.id());
                t.assertEquals(2, thread.size());
                t.assertEquals("A reply", thread.get(1).display().content());
                t.assertEquals("alice", thread.get(1).replyToUsername());
            }
        });

        t.test("Editing your own post updates content and marks it edited", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                Post post = env.postService.create(alice.id(), "Before", null);
                Post edited = env.postService.edit(alice.id(), post.id(), "After");
                t.assertEquals("After", edited.content());
                t.assertTrue("edited flag is set", edited.isEdited());
                t.assertTrue("edited timestamp is positive", edited.editedAt() > 0);
            }
        });

        t.test("Editing somebody else's post is forbidden", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post post = env.postService.create(alice.id(), "Mine", null);
                t.assertThrows(ValidationException.class,
                        () -> env.postService.edit(bob.id(), post.id(), "Hijacked"));
            }
        });

        t.test("Deleting a post cascades to replies and reposts", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                User carol = env.register("carol");
                Post root = env.postService.create(alice.id(), "Root", null);
                env.postService.create(bob.id(), "Reply", root.id());
                env.postService.repost(carol.id(), root.id());
                int removed = env.postService.delete(alice.id(), root.id());
                t.assertEquals(3, removed);
                t.assertTrue("all posts removed", env.posts.all().isEmpty());
            }
        });

        t.test("Deleting somebody else's post is forbidden", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post post = env.postService.create(alice.id(), "Mine", null);
                t.assertThrows(ValidationException.class,
                        () -> env.postService.delete(bob.id(), post.id()));
                t.assertTrue("post still exists", env.posts.findById(post.id()).isPresent());
            }
        });

        t.test("Like toggles update the count and viewer state", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post post = env.postService.create(alice.id(), "Like me", null);
                t.assertTrue("first like", env.postService.toggleLike(bob.id(), post.id()));
                Post liked = env.posts.findById(post.id()).orElseThrow();
                t.assertEquals(1, liked.likeCount());
                t.assertTrue("liked by bob", liked.isLikedBy(bob.id()));
                t.assertFalse("second click unlikes",
                        env.postService.toggleLike(bob.id(), post.id()));
                t.assertEquals(0, env.posts.findById(post.id()).orElseThrow().likeCount());
            }
        });

        t.test("Liking creates a notification for the author", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post post = env.postService.create(alice.id(), "Notify me", null);
                env.postService.toggleLike(bob.id(), post.id());
                List<NotificationService.NotificationView> views =
                        env.notificationService.list(alice.id());
                t.assertEquals(1, views.size());
                t.assertEquals(Notification.Type.LIKE, views.get(0).notification().type());
                t.assertEquals("bob", views.get(0).actor().username());
                t.assertEquals(1, env.notificationService.unreadCount(alice.id()));
            }
        });

        t.test("Follow toggles both sets and notifies the target", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                t.assertTrue("now following", env.auth.toggleFollow(alice.id(), "bob"));
                t.assertTrue("bob follows back-set",
                        env.users.findById(bob.id()).orElseThrow().followerIds().contains(alice.id()));
                t.assertTrue("alice following-set",
                        env.users.findById(alice.id()).orElseThrow().isFollowing(bob.id()));
                t.assertEquals(1, env.notificationService.unreadCount(bob.id()));
                t.assertFalse("unfollow", env.auth.toggleFollow(alice.id(), "bob"));
                t.assertEquals(0, env.users.findById(bob.id()).orElseThrow().followerCount());
            }
        });

        t.test("Following feed only contains followed authors and self", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                User carol = env.register("carol");
                env.auth.toggleFollow(alice.id(), "bob");
                env.postService.create(bob.id(), "From bob", null);
                env.postService.create(carol.id(), "From carol", null);
                FeedService.FeedPage feed = env.feeds.following(alice.id(), 1);
                t.assertEquals(1, feed.items().size());
                t.assertEquals("bob", feed.items().get(0).author().username());
            }
        });

        t.test("Feeds sort newest first", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                Post first = env.postService.create(alice.id(), "First", null);
                Post second = env.postService.create(alice.id(), "Second", null);
                FeedService.FeedPage feed = env.feeds.global(1, alice.id());
                t.assertEquals(second.id(), feed.items().get(0).display().id());
                t.assertEquals(first.id(), feed.items().get(1).display().id());
            }
        });

        t.test("Pagination shows ten per page and clamps oversized pages", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                for (int i = 1; i <= 12; i++) {
                    env.postService.create(alice.id(), "Post " + i, null);
                }
                FeedService.FeedPage pageOne = env.feeds.global(1, null);
                t.assertEquals(10, pageOne.items().size());
                t.assertEquals(2, pageOne.totalPages());
                t.assertTrue("page one has next", pageOne.hasNext());
                FeedService.FeedPage pageTwo = env.feeds.global(2, null);
                t.assertEquals(2, pageTwo.items().size());
                t.assertTrue("page two has previous", pageTwo.hasPrevious());
                FeedService.FeedPage pageFar = env.feeds.global(99, null);
                t.assertEquals(2, pageFar.page());
                t.assertEquals(2, pageFar.items().size());
            }
        });

        t.test("Trending counts only the last 24 hours and caps at five", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                long now = System.currentTimeMillis();
                env.postService.seedPost(alice.id(), "One #java", null, now - 1_000);
                env.postService.seedPost(alice.id(), "Two #java", null, now - 2_000);
                env.postService.seedPost(alice.id(), "Three #security", null, now - 3_000);
                env.postService.seedPost(alice.id(), "Old #oldtag", null,
                        now - 25L * 60L * 60L * 1000L);
                List<TrendingService.TagCount> trends = env.trending.topTags(5, now);
                t.assertEquals("java", trends.get(0).tag());
                t.assertEquals(2, trends.get(0).count());
                t.assertTrue("old tag excluded",
                        trends.stream().noneMatch(tag -> tag.tag().equals("oldtag")));
            }
        });

        t.test("Search finds users, post bodies and hashtags", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                env.register("bob");
                env.postService.create(alice.id(), "Hello #Java world", null);
                SearchService.SearchResults users = env.search.search("ali", null);
                t.assertEquals(1, users.users().size());
                t.assertEquals("alice", users.users().get(0).username());
                SearchService.SearchResults posts = env.search.search("hello", null);
                t.assertEquals(1, posts.posts().size());
                SearchService.SearchResults tags = env.search.search("#java", null);
                t.assertEquals("java", tags.tags().get(0).tag());
                t.assertTrue("empty query returns nothing",
                        env.search.search("   ", null).isEmpty());
            }
        });

        t.test("Replies and mentions create notifications without duplicates", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                User carol = env.register("carol");
                Post root = env.postService.create(alice.id(), "Root post", null);
                env.postService.create(bob.id(), "Hi @alice and @carol", root.id());
                env.postService.create(bob.id(), "A separate @alice mention", null);
                List<NotificationService.NotificationView> aliceViews =
                        env.notificationService.list(alice.id());
                t.assertEquals(2, aliceViews.size());
                t.assertTrue("alice has a reply notification",
                        aliceViews.stream().anyMatch(view ->
                                view.notification().type() == Notification.Type.REPLY));
                t.assertTrue("alice has a mention notification",
                        aliceViews.stream().anyMatch(view ->
                                view.notification().type() == Notification.Type.MENTION));
                t.assertEquals(1, env.notificationService.unreadCount(carol.id()));
            }
        });

        t.test("Mark all notifications read clears the unread badge", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post post = env.postService.create(alice.id(), "Root", null);
                env.postService.create(bob.id(), "Reply", post.id());
                t.assertEquals(1, env.notificationService.unreadCount(alice.id()));
                int changed = env.notificationService.markAllRead(alice.id());
                t.assertEquals(1, changed);
                t.assertEquals(0, env.notificationService.unreadCount(alice.id()));
            }
        });

        t.test("Bio updates are validated and stored", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User updated = env.auth.updateBio(alice.id(), "  Java and coffee  ");
                t.assertEquals("Java and coffee", updated.bio());
                t.assertThrows(ValidationException.class,
                        () -> env.auth.updateBio(alice.id(), "x".repeat(161)));
            }
        });

        t.test("Reposts wrap the original and reject duplicates and self-reposts", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post original = env.postService.create(alice.id(), "Original", null);
                Post repost = env.postService.repost(bob.id(), original.id());
                FeedService.FeedItem item = env.feeds.buildItem(repost, bob.id());
                t.assertEquals(original.id(), item.display().id());
                t.assertEquals("bob", item.reposter().username());
                t.assertEquals("alice", item.author().username());
                t.assertTrue("marked already reposted", item.alreadyReposted());
                t.assertThrows(ValidationException.class,
                        () -> env.postService.repost(bob.id(), original.id()));
                t.assertThrows(ValidationException.class,
                        () -> env.postService.repost(alice.id(), original.id()));
            }
        });

        t.test("Rate limiter allows twenty posts and rejects the twenty-first", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                for (int i = 1; i <= 20; i++) {
                    env.postService.create(alice.id(), "Post " + i, null);
                }
                ValidationException error = t.assertThrows(ValidationException.class,
                        () -> env.postService.create(alice.id(), "Too many", null));
                t.assertContains(error.getMessage(), "too fast");
                env.rateLimiter.reset(alice.id());
                env.postService.create(alice.id(), "After reset", null);
            }
        });
    }
}
