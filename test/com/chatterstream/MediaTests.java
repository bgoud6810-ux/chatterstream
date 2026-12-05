package com.chatterstream;

import com.chatterstream.exception.ValidationException;
import com.chatterstream.media.ByteRange;
import com.chatterstream.media.ImageValidator;
import com.chatterstream.media.MediaStore;
import com.chatterstream.media.Mp4Validator;
import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.service.AppServices;
import com.chatterstream.service.DemoDataSeeder;
import com.chatterstream.service.PostService;
import com.chatterstream.web.HtmlRenderer;
import com.chatterstream.web.Router;
import com.chatterstream.web.SessionManager;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Tests for the media pipeline, seeded community and discover pages.
 *
 * <p>Video fixtures are generated in memory: a valid ISO base media header plus
 * a {@code moov/mvhd} box is enough to exercise signature checks, duration
 * parsing, streaming uploads and HTTP byte ranges without shipping binary test
 * files.</p>
 */
public final class MediaTests {

    private static final Pattern CSRF_PATTERN =
            Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");
    private static final Pattern MEDIA_PATTERN =
            Pattern.compile("/media/([a-f0-9-]{36})");
    private static final Pattern IMAGE_PATTERN =
            Pattern.compile("/img/([a-f0-9-]{36})");
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");
    private static final byte[] JPEG = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01};
    private static final byte[] WEBP = new byte[]{
            'R', 'I', 'F', 'F', 0x1A, 0x00, 0x00, 0x00,
            'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    private MediaTests() {
        // suite
    }

    /**
     * Runs media tests.
     *
     * @param t runner
     */
    public static void run(TestRunner t) {
        t.test("MP4 signature accepts ftyp and rejects other files", () -> {
            try (TestEnv env = TestEnv.create()) {
                Path video = env.directory.resolve("ok.mp4");
                Files.write(video, mp4(2_000, 1_000, false));
                t.assertTrue("valid ftyp", Mp4Validator.hasFtyp(video));
                Path text = env.directory.resolve("not.mp4");
                Files.writeString(text, "this is not a video");
                t.assertFalse("plain text rejected", Mp4Validator.hasFtyp(text));
                t.assertFalse("short header rejected", Mp4Validator.hasFtyp(new byte[4]));
            }
        });

        t.test("MP4 duration reads mvhd even when moov is at the end", () -> {
            try (TestEnv env = TestEnv.create()) {
                Path video = env.directory.resolve("trailer.mp4");
                Files.write(video, mp4(5_250, 1_000, true));
                t.assertEquals(5_250L, Mp4Validator.durationMillis(video));
                Path broken = env.directory.resolve("broken.mp4");
                Files.write(broken, mp4(5_250, 1_000, false));
                t.assertEquals(-1L, Mp4Validator.durationMillis(broken));
            }
        });

        t.test("MediaStore stores and deletes a valid MP4", () -> {
            try (TestEnv env = TestEnv.create()) {
                Path upload = env.directory.resolve("upload.mp4");
                Files.write(upload, mp4(3_000, 1_000, true));
                MediaStore.StoredVideo stored = env.mediaStore.storeVideo(upload);
                t.assertTrue("safe generated id", MediaStore.safeId(stored.id()));
                t.assertEquals(3_000L, stored.durationMs());
                t.assertTrue("file exists", Files.exists(env.mediaStore.videoFile(stored.id())));
                env.mediaStore.deleteVideo(stored.id());
                t.assertTrue("file removed", env.mediaStore.videoFile(stored.id()) == null);
            }
        });

        t.test("MediaStore rejects a file that is not MP4", () -> {
            try (TestEnv env = TestEnv.create()) {
                Path text = env.directory.resolve("fake.mp4");
                Files.writeString(text, "not an mp4");
                t.assertThrows(ValidationException.class,
                        () -> env.mediaStore.storeVideo(text));
            }
        });

        t.test("MediaStore rejects a video of three minutes or longer", () -> {
            try (TestEnv env = TestEnv.create()) {
                Path longVideo = env.directory.resolve("long.mp4");
                Files.write(longVideo, mp4(180_000, 1_000, true));
                t.assertThrows(ValidationException.class,
                        () -> env.mediaStore.storeVideo(longVideo));
            }
        });

        t.test("MediaStore rejects a video over 50 MB", () -> {
            try (TestEnv env = TestEnv.create()) {
                Path huge = env.directory.resolve("huge.mp4");
                Files.write(huge, mp4(1_000, 1_000, true));
                try (var raf = new java.io.RandomAccessFile(huge.toFile(), "rw")) {
                    raf.setLength(MediaStore.MAX_VIDEO_BYTES + 1L);
                }
                ValidationException error = t.assertThrows(ValidationException.class,
                        () -> env.mediaStore.storeVideo(huge));
                t.assertContains(error.getMessage(), "50 MB");
            }
        });

        t.test("ByteRange parses standard, open-ended and suffix ranges", () -> {
            ByteRange standard = ByteRange.parse("bytes=10-19", 100L).orElseThrow();
            t.assertEquals(10L, standard.start());
            t.assertEquals(19L, standard.end());
            t.assertEquals(10L, standard.length());

            ByteRange open = ByteRange.parse("bytes=90-", 100L).orElseThrow();
            t.assertEquals(90L, open.start());
            t.assertEquals(99L, open.end());

            ByteRange suffix = ByteRange.parse("bytes=-5", 100L).orElseThrow();
            t.assertEquals(95L, suffix.start());
            t.assertEquals(99L, suffix.end());

            ByteRange clamped = ByteRange.parse("bytes=90-500", 100L).orElseThrow();
            t.assertEquals(99L, clamped.end());
        });

        t.test("ByteRange rejects invalid, multiple and unsatisfiable ranges", () -> {
            t.assertTrue("no header", ByteRange.parse(null, 100L).isEmpty());
            t.assertTrue("wrong unit", ByteRange.parse("items=0-1", 100L).isEmpty());
            t.assertTrue("multiple ranges", ByteRange.parse("bytes=0-1,3-4", 100L).isEmpty());
            t.assertTrue("reversed", ByteRange.parse("bytes=9-4", 100L).isEmpty());
            t.assertTrue("past end", ByteRange.parse("bytes=100-", 100L).isEmpty());
            t.assertTrue("empty suffix", ByteRange.parse("bytes=-", 100L).isEmpty());
            t.assertTrue("not a number", ByteRange.parse("bytes=a-b", 100L).isEmpty());
            t.assertTrue("empty file", ByteRange.parse("bytes=0-0", 0L).isEmpty());
        });

        t.test("Media ids reject traversal and unsafe characters", () -> {
            try (TestEnv env = TestEnv.create()) {
                String[] unsafe = {"../users.tsv", "..\\users.tsv", "abc", "",
                        "../../etc/passwd", "0123456789abcdef"};
                for (String id : unsafe) {
                    t.assertTrue("rejected " + id, env.mediaStore.videoFile(id) == null);
                    t.assertTrue("rejected image " + id, env.mediaStore.imageFile(id) == null);
                    t.assertFalse("safeId false " + id, MediaStore.safeId(id));
                }
            }
        });

        t.test("A video-only post is allowed and appears in reels", () -> {
            try (TestEnv env = TestEnv.create()) {
                User user = env.register("reeluser");
                Path upload = env.directory.resolve("clip.mp4");
                Files.write(upload, mp4(4_000, 1_000, true));
                MediaStore.StoredVideo stored = env.mediaStore.storeVideo(upload);
                Post post = env.postService.createWithMedia(user.id(), "", null,
                        stored.id(), stored.durationMs(), stored.sizeBytes(), List.of());
                t.assertTrue("has video", post.hasVideo());
                t.assertTrue("empty text", post.content().isEmpty());
                t.assertEquals(1, env.feeds.reels(1, null).items().size());
                t.assertEquals(1, env.feeds.profileVideos("reeluser", 1, null)
                        .orElseThrow().items().size());
            }
        });

        t.test("Deleting a video post removes the stored file", () -> {
            try (TestEnv env = TestEnv.create()) {
                User user = env.register("deleter");
                Path upload = env.directory.resolve("delete.mp4");
                Files.write(upload, mp4(2_000, 1_000, true));
                MediaStore.StoredVideo stored = env.mediaStore.storeVideo(upload);
                Post post = env.postService.seedPostWithMedia(user.id(), "bye", null,
                        System.currentTimeMillis(), stored.id(), stored.durationMs(),
                        stored.sizeBytes(), List.of());
                env.postService.delete(user.id(), post.id());
                t.assertTrue("video file gone", env.mediaStore.videoFile(stored.id()) == null);
                t.assertTrue("post gone", env.posts.findById(post.id()).isEmpty());
            }
        });

        t.test("Video upload rate limit allows five and rejects the sixth", () -> {
            try (TestEnv env = TestEnv.create()) {
                User user = env.register("uploadlimit");
                for (int i = 0; i < PostService.VIDEO_UPLOAD_LIMIT; i++) {
                    env.postService.createWithMedia(user.id(), "clip " + i, null,
                            UUID.randomUUID().toString(), 1_000L, 100L, List.of());
                }
                ValidationException error = t.assertThrows(ValidationException.class,
                        () -> env.postService.createWithMedia(user.id(), "too many", null,
                                UUID.randomUUID().toString(), 1_000L, 100L, List.of()));
                t.assertContains(error.getMessage(), "five videos");
            }
        });

        t.test("Seeded community is versioned, replaces old data and imports images", () -> {
            Path data = Files.createTempDirectory("chatter-seed-");
            Path assets = Files.createTempDirectory("chatter-assets-");
            Path seed = Files.createTempDirectory("chatter-seed-media-");
            try {
                Path images = Files.createDirectories(seed.resolve("images"));
                Files.write(images.resolve("sunset-01.png"), PNG);
                Files.write(images.resolve("sunset-02.png"), PNG);
                Files.write(images.resolve("coffee-01.png"), PNG);
                AppServices services = AppServices.create(data, assets, seed);
                services.auth.register("olduser", "password123", null);
                t.assertTrue("first seed applies",
                        DemoDataSeeder.seedIfNeeded(services));
                t.assertTrue("demo exists", services.auth.findByUsername("demo").isPresent());
                t.assertTrue("old user replaced",
                        services.auth.findByUsername("olduser").isEmpty());
                t.assertEquals(22, services.auth.userCount());

                List<Post> all = services.postRepository().all();
                long topLevel = all.stream()
                        .filter(post -> post.parentId() == null && post.repostOfId() == null)
                        .count();
                t.assertTrue("80-100 top-level posts but was " + topLevel,
                        topLevel >= 80 && topLevel <= 100);
                long replies = all.stream().filter(post -> post.parentId() != null).count();
                long reposts = all.stream().filter(post -> post.repostOfId() != null).count();
                t.assertTrue("30+ replies but was " + replies, replies >= 30);
                t.assertTrue("15+ reposts but was " + reposts, reposts >= 15);

                List<Post> imagePosts = all.stream().filter(Post::hasImages).toList();
                t.assertTrue("image posts imported", imagePosts.size() >= 2);
                for (Post post : imagePosts) {
                    t.assertContains(post.content(), "\n");
                    t.assertContains(post.content(), "#");
                    t.assertTrue("one to four images",
                            post.imageIds().size() >= 1 && post.imageIds().size() <= 4);
                    for (String imageId : post.imageIds()) {
                        t.assertTrue("stored image " + imageId,
                                services.mediaStore.imageFile(imageId) != null);
                    }
                }

                int before = services.auth.userCount();
                t.assertFalse("second seed is a no-op",
                        DemoDataSeeder.seedIfNeeded(services));
                t.assertEquals(before, services.auth.userCount());
                t.assertTrue("marker written",
                        Files.isRegularFile(data.resolve("seed.version")));
            } finally {
                deleteTree(data);
                deleteTree(assets);
                deleteTree(seed);
            }
        });

        t.test("Missing seed media falls back to text without failing", () -> {
            Path data = Files.createTempDirectory("chatter-seed-empty-");
            Path assets = Files.createTempDirectory("chatter-assets-empty-");
            Path seed = Files.createTempDirectory("chatter-seed-missing-");
            try {
                AppServices services = AppServices.create(data, assets, seed);
                t.assertTrue("seeded without media", DemoDataSeeder.seedIfNeeded(services));
                t.assertTrue("no media posts",
                        services.postRepository().all().stream().noneMatch(Post::hasMedia));
            } finally {
                deleteTree(data);
                deleteTree(assets);
                deleteTree(seed);
            }
        });

        t.test("Multipart video upload creates a post and serves the file", () -> {
            byte[] video = mp4(4_200, 1_000, true);
            try (WebServer web = new WebServer()) {
                String cookie = login(web, "uploader");
                Response home = web.get("/", cookie);
                Response created = web.postMultipart("/post",
                        Map.of("content", "Sunset clip #hike", "_csrf", csrf(home.text())),
                        List.of(new Part("video", "sunset.mp4", "video/mp4", video)), cookie);
                t.assertEquals(303, created.status());
                t.assertEquals("/", created.header("Location"));

                Response feed = web.get("/", cookie);
                t.assertContains(feed.text(), "<video");
                t.assertContains(feed.text(), "Sunset clip");
                String videoId = first(MEDIA_PATTERN, feed.text());
                t.assertTrue("video id present", videoId != null);

                Response media = web.get("/media/" + videoId);
                t.assertEquals(200, media.status());
                t.assertContains(media.header("Content-Type"), "video/mp4");
                t.assertEquals("bytes", media.header("Accept-Ranges"));
                t.assertEquals(video.length, media.body().length);
                t.assertTrue("content length",
                        media.header("Content-Length").equals(Integer.toString(video.length)));
            }
        });

        t.test("Video route supports 206 ranges and 416 for bad ranges", () -> {
            byte[] video = mp4(6_000, 1_000, true);
            try (WebServer web = new WebServer()) {
                String cookie = login(web, "ranger");
                String token = csrf(web.get("/", cookie).text());
                web.postMultipart("/post", Map.of("content", "", "_csrf", token),
                        List.of(new Part("video", "clip.mp4", "video/mp4", video)), cookie);
                String videoId = first(MEDIA_PATTERN, web.get("/", cookie).text());
                t.assertTrue("uploaded", videoId != null);

                Response partial = web.get("/media/" + videoId, null, "bytes=0-9");
                t.assertEquals(206, partial.status());
                t.assertEquals(10, partial.body().length);
                t.assertEquals("bytes 0-9/" + video.length,
                        partial.header("Content-Range"));

                Response suffix = web.get("/media/" + videoId, null, "bytes=-5");
                t.assertEquals(206, suffix.status());
                t.assertEquals(5, suffix.body().length);
                t.assertTrue("suffix bytes match",
                        java.util.Arrays.equals(java.util.Arrays.copyOfRange(video,
                                video.length - 5, video.length), suffix.body()));

                Response invalid = web.get("/media/" + videoId, null, "bytes=999999-");
                t.assertEquals(416, invalid.status());
                t.assertEquals("bytes */" + video.length, invalid.header("Content-Range"));
            }
        });

        t.test("Unknown and traversal media paths return friendly 404s", () -> {
            try (WebServer web = new WebServer()) {
                Response missing = web.get("/media/not-a-uuid");
                t.assertEquals(404, missing.status());
                Response traversal = web.get("/media/..%2F..%2Fusers.tsv");
                t.assertEquals(404, traversal.status());
                Response imageTraversal = web.get("/img/..%2F..%2Fusers.tsv");
                t.assertEquals(404, imageTraversal.status());
                Response photoMissing = web.get("/photo/not-a-uuid");
                t.assertEquals(404, photoMissing.status());
            }
        });

        t.test("Multipart image upload creates an image-only post", () -> {
            try (WebServer web = new WebServer()) {
                String cookie = login(web, "photographer");
                String token = csrf(web.get("/", cookie).text());
                Response created = web.postMultipart("/post",
                        Map.of("content", "", "_csrf", token),
                        List.of(new Part("images", "sunset-01.png", "image/png", PNG)), cookie);
                t.assertEquals(303, created.status());

                Response feed = web.get("/", cookie);
                t.assertContains(feed.text(), "<img src=\"/img/");
                String imageId = first(IMAGE_PATTERN, feed.text());
                t.assertTrue("image id present", imageId != null);

                Response image = web.get("/img/" + imageId);
                t.assertEquals(200, image.status());
                t.assertContains(image.header("Content-Type"), "image/png");
                t.assertTrue("image bytes match",
                        java.util.Arrays.equals(PNG, image.body()));

                Response photo = web.get("/photo/" + imageId);
                t.assertEquals(200, photo.status());
                t.assertContains(photo.text(), "photo-large");
                t.assertContains(photo.text(), "/img/" + imageId);
            }
        });

        t.test("Image signatures distinguish JPEG, PNG and WebP", () -> {
            t.assertEquals("jpg", ImageValidator.detect(JPEG, JPEG.length).extension());
            t.assertEquals("image/png", ImageValidator.detect(PNG, PNG.length).contentType());
            t.assertEquals("webp", ImageValidator.detect(WEBP, WEBP.length).extension());
            byte[] text = "not an image".getBytes(StandardCharsets.UTF_8);
            t.assertTrue("text rejected", ImageValidator.detect(text, text.length) == null);
        });

        t.test("MediaStore rejects oversized images and stores real ones", () -> {
            try (TestEnv env = TestEnv.create()) {
                Path image = env.directory.resolve("photo.png");
                Files.write(image, PNG);
                MediaStore.StoredImage stored = env.mediaStore.storeImage(image);
                t.assertEquals("png", stored.extension());
                t.assertEquals("image/png", stored.contentType());
                t.assertTrue("stored", Files.exists(env.mediaStore.imageFile(stored.id())));
                env.mediaStore.deleteImage(stored.id());
                t.assertTrue("removed", env.mediaStore.imageFile(stored.id()) == null);

                Path huge = env.directory.resolve("huge.png");
                Files.write(huge, PNG);
                try (var raf = new java.io.RandomAccessFile(huge.toFile(), "rw")) {
                    raf.setLength(MediaStore.MAX_IMAGE_BYTES + 1L);
                }
                ValidationException error = t.assertThrows(ValidationException.class,
                        () -> env.mediaStore.storeImage(huge));
                t.assertContains(error.getMessage(), "8 MB");
            }
        });

        t.test("Five photos are rejected without storing files", () -> {
            try (WebServer web = new WebServer()) {
                String cookie = login(web, "toomany");
                String token = csrf(web.get("/", cookie).text());
                List<Part> files = new ArrayList<>();
                for (int i = 0; i < 5; i++) {
                    files.add(new Part("images", "photo-" + i + ".png", "image/png", PNG));
                }
                Response created = web.postMultipart("/post",
                        Map.of("content", "too many", "_csrf", token), files, cookie);
                t.assertEquals(303, created.status());
                Response feed = web.get("/", cookie);
                t.assertContains(feed.text(), "up to four photos");
                t.assertTrue("no post stored",
                        web.services.postRepository().all().isEmpty());
                try (Stream<Path> entries = Files.list(
                        web.services.mediaStore.imageDirectory())) {
                    t.assertEquals(0L, entries.count());
                }
            }
        });

        t.test("A non-MP4 upload is rejected with a clear message", () -> {
            try (WebServer web = new WebServer()) {
                String cookie = login(web, "badupload");
                String token = csrf(web.get("/", cookie).text());
                Response created = web.postMultipart("/post",
                        Map.of("content", "not a video", "_csrf", token),
                        List.of(new Part("video", "fake.mp4", "video/mp4",
                                "hello".getBytes(StandardCharsets.UTF_8))), cookie);
                t.assertEquals(303, created.status());
                t.assertContains(web.get("/", cookie).text(), "does not look like an MP4");
                t.assertTrue("no post stored",
                        web.services.postRepository().all().isEmpty());
            }
        });

        t.test("Multipart upload without a CSRF token is rejected with 403", () -> {
            try (WebServer web = new WebServer()) {
                String cookie = login(web, "csrfupload");
                Response created = web.postMultipart("/post",
                        Map.of("content", "no token"),
                        List.of(new Part("video", "clip.mp4", "video/mp4",
                                mp4(1_000, 1_000, true))), cookie);
                t.assertEquals(403, created.status());
                t.assertContains(created.text(), "Security check failed");
                t.assertTrue("no post stored",
                        web.services.postRepository().all().isEmpty());
            }
        });

        t.test("Explore renders its six sections and media links", () -> {
            try (WebServer web = new WebServer()) {
                User user = web.services.auth.register("explorer", "password123", null);
                Path image = web.directory.resolve("explore.png");
                Files.write(image, PNG);
                MediaStore.StoredImage storedImage = web.services.mediaStore.storeImage(image);
                Path video = web.directory.resolve("explore.mp4");
                Files.write(video, mp4(3_000, 1_000, true));
                MediaStore.StoredVideo storedVideo = web.services.mediaStore.storeVideo(video);
                web.services.postService.seedPostWithMedia(user.id(), "photo day #city", null,
                        System.currentTimeMillis(), null, 0L, 0L,
                        List.of(storedImage.id()));
                web.services.postService.seedPostWithMedia(user.id(), "video day #hike", null,
                        System.currentTimeMillis() - 1_000L, storedVideo.id(),
                        storedVideo.durationMs(), storedVideo.sizeBytes(), List.of());

                Response explore = web.get("/explore");
                t.assertEquals(200, explore.status());
                t.assertContains(explore.text(), "Trending now");
                t.assertContains(explore.text(), ">Reels<");
                t.assertContains(explore.text(), "Photo highlights");
                t.assertContains(explore.text(), "Hashtag groups");
                t.assertContains(explore.text(), "People to follow");
                t.assertContains(explore.text(), "Latest from the community");
                t.assertContains(explore.text(), "href=\"/reels\"");
                t.assertContains(explore.text(), "explore-photo");
                t.assertContains(explore.text(), "explore-reel");
            }
        });

        t.test("Reels show five videos per page", () -> {
            try (WebServer web = new WebServer()) {
                User user = web.services.auth.register("reelmaker", "password123", null);
                for (int i = 0; i < 6; i++) {
                    Path video = web.directory.resolve("reel-" + i + ".mp4");
                    Files.write(video, mp4(1_000 + i * 500, 1_000, true));
                    MediaStore.StoredVideo stored = web.services.mediaStore.storeVideo(video);
                    web.services.postService.seedPostWithMedia(user.id(), "reel " + i, null,
                            System.currentTimeMillis() - i * 1_000L, stored.id(),
                            stored.durationMs(), stored.sizeBytes(), List.of());
                }
                Response pageOne = web.get("/reels");
                t.assertEquals(200, pageOne.status());
                t.assertContains(pageOne.text(), "href=\"/reels\"");
                t.assertEquals(5, count(pageOne.text(), "<article class=\"reel\">"));
                Response pageTwo = web.get("/reels?page=2");
                t.assertEquals(1, count(pageTwo.text(), "<article class=\"reel\">"));
                t.assertContains(pageTwo.text(), "Page 2 of 2");
            }
        });

        t.test("Profile videos filter hides text-only chats", () -> {
            try (WebServer web = new WebServer()) {
                User user = web.services.auth.register("filmer", "password123", null);
                web.services.postService.create(user.id(), "just words", null);
                Path video = web.directory.resolve("profile.mp4");
                Files.write(video, mp4(2_500, 1_000, true));
                MediaStore.StoredVideo stored = web.services.mediaStore.storeVideo(video);
                web.services.postService.seedPostWithMedia(user.id(), "clip caption", null,
                        System.currentTimeMillis(), stored.id(), stored.durationMs(),
                        stored.sizeBytes(), List.of());

                Response videos = web.get("/u/filmer/videos");
                t.assertEquals(200, videos.status());
                t.assertContains(videos.text(), "clip caption");
                t.assertNotContains(videos.text(), "just words");
                t.assertContains(videos.text(), "Videos");
                t.assertContains(web.get("/u/filmer").text(), "just words");
            }
        });

        t.test("Login and register use the frosted auth background", () -> {
            Path assets = Files.createTempDirectory("chatter-auth-assets-");
            try {
                Files.write(assets.resolve("login-bg.png"), PNG);
                try (WebServer web = new WebServer(assets)) {
                    for (String path : List.of("/login", "/register")) {
                        Response page = web.get(path);
                        t.assertEquals(200, page.status());
                        t.assertContains(page.text(), "body class=\"auth-page\"");
                        t.assertContains(page.text(), "/static/login-bg.png");
                        t.assertContains(page.text(), "auth-card");
                        t.assertContains(page.text(), "backdrop-filter");
                        t.assertNotContains(page.text(), "class=\"topbar\"");
                        t.assertNotContains(page.text(), "class=\"nav-links\"");
                    }
                    Response home = web.get("/");
                    t.assertNotContains(home.text(), "body class=\"auth-page\"");
                    t.assertContains(home.text(), "class=\"topbar\"");
                    t.assertContains(home.text(), "--bg:#f4f5fb");
                }
            } finally {
                deleteTree(assets);
            }
        });

        t.test("Login background is served with caching and a content length", () -> {
            Path assets = Files.createTempDirectory("chatter-static-assets-");
            try {
                Files.write(assets.resolve("login-bg.png"), PNG);
                try (WebServer web = new WebServer(assets)) {
                    Response response = web.get("/static/login-bg.png");
                    t.assertEquals(200, response.status());
                    t.assertEquals("image/png", response.header("Content-Type"));
                    t.assertEquals(Integer.toString(PNG.length),
                            response.header("Content-Length"));
                    t.assertContains(response.header("Cache-Control"), "public");
                    t.assertContains(response.header("Cache-Control"), "max-age=86400");
                    t.assertEquals("nosniff",
                            response.header("X-Content-Type-Options"));
                    t.assertTrue("static bytes match",
                            java.util.Arrays.equals(PNG, response.body()));

                    Response alias = web.get("/static/background.png");
                    t.assertEquals(200, alias.status());
                }
            } finally {
                deleteTree(assets);
            }
        });

        t.test("A missing background falls back to the gradient without crashing", () -> {
            Path assets = Files.createTempDirectory("chatter-no-assets-");
            try (WebServer web = new WebServer(assets)) {
                Response missing = web.get("/static/login-bg.png");
                t.assertEquals(404, missing.status());
                Response login = web.get("/login");
                t.assertEquals(200, login.status());
                t.assertContains(login.text(), "auth-page");
                t.assertContains(login.text(), "linear-gradient(135deg,#c9b6ff,#8fb8ff)");
                t.assertEquals(200, web.get("/").status());
            } finally {
                deleteTree(assets);
            }
        });
    }

    private static byte[] mp4(long durationMs, int timescale, boolean includeMoov) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] brands = concat("isom".getBytes(StandardCharsets.ISO_8859_1), u32(0),
                "isom".getBytes(StandardCharsets.ISO_8859_1),
                "mp42".getBytes(StandardCharsets.ISO_8859_1));
        output.writeBytes(box("ftyp", brands));
        if (includeMoov) {
            output.writeBytes(box("mdat", new byte[64]));
            ByteArrayOutputStream mvhd = new ByteArrayOutputStream();
            mvhd.writeBytes(u32(0));
            mvhd.writeBytes(u32(0));
            mvhd.writeBytes(u32(0));
            mvhd.writeBytes(u32(timescale));
            mvhd.writeBytes(u32(durationMs));
            mvhd.writeBytes(u32(0x00010000));
            mvhd.writeBytes(new byte[]{0x01, 0x00});
            mvhd.writeBytes(new byte[2]);
            mvhd.writeBytes(new byte[8]);
            mvhd.writeBytes(new byte[36]);
            mvhd.writeBytes(new byte[24]);
            mvhd.writeBytes(u32(2));
            output.writeBytes(box("moov", box("mvhd", mvhd.toByteArray())));
        }
        return output.toByteArray();
    }

    private static byte[] box(String type, byte[] payload) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.writeBytes(u32(payload.length + 8L));
        output.writeBytes(type.getBytes(StandardCharsets.ISO_8859_1));
        output.writeBytes(payload);
        return output.toByteArray();
    }

    private static byte[] u32(long value) {
        return new byte[]{
                (byte) (value >>> 24), (byte) (value >>> 16),
                (byte) (value >>> 8), (byte) value};
    }

    private static byte[] concat(byte[]... arrays) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] array : arrays) {
            output.writeBytes(array);
        }
        return output.toByteArray();
    }

    private static String csrf(String html) {
        Matcher matcher = CSRF_PATTERN.matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static String first(Pattern pattern, String html) {
        Matcher matcher = pattern.matcher(html);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static int count(String text, String needle) {
        int count = 0;
        int from = 0;
        while ((from = text.indexOf(needle, from)) >= 0) {
            count++;
            from += needle.length();
        }
        return count;
    }

    private static String login(WebServer web, String username)
            throws IOException, InterruptedException {
        if (web.services.auth.findByUsername(username).isEmpty()) {
            web.services.auth.register(username, "password123", null);
        }
        Response page = web.get("/login");
        Response response = web.postForm("/login", Map.of(
                "username", username,
                "password", "password123",
                "_csrf", csrf(page.text())), page.cookie());
        if (response.status() != 303) {
            throw new AssertionError("login failed with " + response.status());
        }
        return response.cookie();
    }

    private static void deleteTree(Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // best effort
                }
            });
        } catch (IOException ignored) {
            // best effort
        }
    }

    private record Part(String field, String fileName, String contentType, byte[] data) {
    }

    private record Response(int status, byte[] body, HttpHeaders headers) {

        private String text() {
            return new String(body, StandardCharsets.UTF_8);
        }

        private String header(String name) {
            Optional<String> value = headers.firstValue(name);
            return value.orElse("");
        }

        private String cookie() {
            List<String> values = headers.allValues("Set-Cookie");
            if (values.isEmpty()) {
                return null;
            }
            String raw = values.get(values.size() - 1);
            int semicolon = raw.indexOf(';');
            return semicolon < 0 ? raw : raw.substring(0, semicolon);
        }
    }

    private static final class WebServer implements AutoCloseable {

        private final Path directory;
        private final Path assets;
        private final Path seed;
        private final AppServices services;
        private final HttpServer server;
        private final ExecutorService executor;
        private final HttpClient client;
        private final String base;

        private WebServer() throws IOException {
            this(null);
        }

        private WebServer(Path explicitAssets) throws IOException {
            directory = Files.createTempDirectory("chatter-media-web-");
            assets = explicitAssets == null
                    ? Files.createTempDirectory("chatter-media-assets-")
                    : explicitAssets;
            seed = Files.createTempDirectory("chatter-media-seed-");
            services = AppServices.create(directory, assets, seed);
            SessionManager sessions = new SessionManager();
            HtmlRenderer renderer = new HtmlRenderer(services);
            Router router = new Router(services, sessions, renderer);
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            executor = Executors.newFixedThreadPool(4);
            server.setExecutor(executor);
            server.createContext("/", router);
            server.start();
            base = "http://127.0.0.1:" + server.getAddress().getPort();
            client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
        }

        private Response get(String path) throws IOException, InterruptedException {
            return get(path, null, null);
        }

        private Response get(String path, String cookie)
                throws IOException, InterruptedException {
            return get(path, cookie, null);
        }

        private Response get(String path, String cookie, String range)
                throws IOException, InterruptedException {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .timeout(Duration.ofSeconds(15))
                    .GET();
            if (cookie != null) {
                request.header("Cookie", cookie);
            }
            if (range != null) {
                request.header("Range", range);
            }
            return send(request.build());
        }

        private Response postForm(String path, Map<String, String> form, String cookie)
                throws IOException, InterruptedException {
            String body = form.entrySet().stream()
                    .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                    .collect(Collectors.joining("&"));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (cookie != null) {
                request.header("Cookie", cookie);
            }
            return send(request.build());
        }

        private Response postMultipart(String path, Map<String, String> fields,
                                       List<Part> files, String cookie)
                throws IOException, InterruptedException {
            String boundary = "----chatter" + UUID.randomUUID().toString().replace("-", "");
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            for (Map.Entry<String, String> entry : new LinkedHashMap<>(fields).entrySet()) {
                body.writeBytes(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
                body.writeBytes(("Content-Disposition: form-data; name=\""
                        + entry.getKey() + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                body.writeBytes(entry.getValue().getBytes(StandardCharsets.UTF_8));
                body.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            for (Part file : files) {
                body.writeBytes(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
                body.writeBytes(("Content-Disposition: form-data; name=\""
                        + file.field() + "\"; filename=\"" + file.fileName()
                        + "\"\r\nContent-Type: " + file.contentType() + "\r\n\r\n")
                        .getBytes(StandardCharsets.UTF_8));
                body.writeBytes(file.data());
                body.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            body.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
            if (cookie != null) {
                request.header("Cookie", cookie);
            }
            return send(request.build());
        }

        private Response send(HttpRequest request) throws IOException, InterruptedException {
            HttpResponse<byte[]> response = client.send(request,
                    HttpResponse.BodyHandlers.ofByteArray());
            return new Response(response.statusCode(), response.body(), response.headers());
        }

        private static String encode(String value) {
            return URLEncoder.encode(value, StandardCharsets.UTF_8);
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
            deleteTree(directory);
            deleteTree(assets);
            deleteTree(seed);
        }
    }
}
