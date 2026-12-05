package com.chatterstream;

import com.chatterstream.model.Notification;
import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.repository.NotificationRepository;
import com.chatterstream.repository.PostRepository;
import com.chatterstream.repository.UserRepository;
import com.chatterstream.service.AppServices;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Persistence tests: reload repositories from disk, verify relationships,
 * likes, notifications and escaped content, and check atomic-write hygiene.
 */
public final class PersistenceTests {

    private PersistenceTests() {
        // suite
    }

    /**
     * Runs persistence tests.
     *
     * @param t runner
     */
    public static void run(TestRunner t) {
        t.test("Users and follows survive a repository reload", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                env.auth.updateBio(alice.id(), "Java fan");
                env.auth.toggleFollow(alice.id(), "bob");

                UserRepository reloaded = new UserRepository(
                        env.directory.resolve("users.tsv"));
                User loadedAlice = reloaded.findByUsername("alice").orElseThrow();
                t.assertEquals("Java fan", loadedAlice.bio());
                t.assertTrue("following persisted", loadedAlice.isFollowing(bob.id()));
                t.assertTrue("follower persisted", reloaded.findByUsername("bob")
                        .orElseThrow().followerIds().contains(alice.id()));
            }
        });

        t.test("Posts, replies and likes survive a repository reload", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post root = env.postService.create(alice.id(), "Root\nline two", null);
                Post reply = env.postService.create(bob.id(), "Reply with a tab\tinside", root.id());
                env.postService.toggleLike(bob.id(), root.id());

                PostRepository reloaded = new PostRepository(env.directory.resolve("posts.tsv"));
                t.assertEquals(2, reloaded.all().size());
                Post loadedRoot = reloaded.findById(root.id()).orElseThrow();
                Post loadedReply = reloaded.findById(reply.id()).orElseThrow();
                t.assertEquals("Root\nline two", loadedRoot.content());
                t.assertEquals(root.id(), loadedReply.parentId());
                t.assertEquals(1, loadedRoot.likeCount());
                t.assertTrue("like persisted", loadedRoot.isLikedBy(bob.id()));
            }
        });

        t.test("Notifications survive a repository reload", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                User bob = env.register("bob");
                Post post = env.postService.create(alice.id(), "Notify", null);
                env.postService.toggleLike(bob.id(), post.id());
                NotificationRepository reloaded = new NotificationRepository(
                        env.directory.resolve("notifications.tsv"));
                List<Notification> notifications = reloaded.forRecipient(alice.id(), 10);
                t.assertEquals(1, notifications.size());
                t.assertEquals(Notification.Type.LIKE, notifications.get(0).type());
                t.assertEquals(1, reloaded.unreadCount(alice.id()));
            }
        });

        t.test("Tabs, newlines, quotes and backslashes round-trip through TSV", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                String content = "Line one\nLine two\ttabbed \\ slash \"quoted\" & more";
                Post post = env.postService.create(alice.id(), content, null);
                PostRepository reloaded = new PostRepository(env.directory.resolve("posts.tsv"));
                t.assertEquals(content, reloaded.findById(post.id()).orElseThrow().content());
            }
        });

        t.test("Atomic writes leave no temporary files behind", () -> {
            try (TestEnv env = TestEnv.create()) {
                User alice = env.register("alice");
                env.postService.create(alice.id(), "Trigger saves", null);
                try (Stream<Path> files = Files.list(env.directory)) {
                    long tempFiles = files.filter(path ->
                            path.getFileName().toString().contains(".tmp-")).count();
                    t.assertEquals(0L, tempFiles);
                }
            }
        });

        t.test("A full service container reloads users and posts", () -> {
            Path directory = Files.createTempDirectory("chatter-app-");
            try {
                AppServices first = AppServices.create(directory);
                User user = first.auth.register("persisted", "secret1", null);
                Post post = first.postService.create(user.id(), "Still here", null);

                AppServices second = AppServices.create(directory);
                t.assertEquals(1, second.auth.userCount());
                t.assertEquals(user.id(), second.auth.login("persisted", "secret1").id());
                t.assertEquals(1, second.feeds.global(1, null).items().size());
                t.assertEquals(post.id(), second.feeds.global(1, null)
                        .items().get(0).display().id());
            } finally {
                try (Stream<Path> paths = Files.walk(directory)) {
                    paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (Exception ignored) {
                            // best effort
                        }
                    });
                }
            }
        });
    }
}
