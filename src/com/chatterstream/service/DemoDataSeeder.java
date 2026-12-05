package com.chatterstream.service;

import com.chatterstream.media.MediaStore;
import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.util.FileStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;

/**
 * Versioned demo community loader.
 *
 * <p>A small marker file records the seed version. When the marker is missing
 * or older than {@link #SEED_VERSION}, the old demo data is replaced
 * automatically; when it is current, startup is a no-op. Real accounts are never
 * touched by a version that has already been applied.</p>
 *
 * <p>All content is created through the normal services, so seeded posts obey
 * the same validation and notification rules as live posts. Timestamps are
 * spread over the previous seven days. Optional MP4 files under
 * {@code seed-media} and images under {@code seed-media/images} are validated,
 * copied into managed storage and attached to seeded posts; missing media is
 * skipped with a printed instruction instead of failing startup.</p>
 */
public final class DemoDataSeeder {

    /** Current seed format version. */
    public static final int SEED_VERSION = 2;
    private static final String MARKER_FILE = "seed.version";
    private static final int BASE_POST_COUNT = 84;

    private static final String[] BASE_POSTS = {
        "Sunrise on the ridge. The air was cold and the light was perfect. #hike #sunrise #freshair",
        "Found a tiny bakery down a side street. The cardamom bun was unreal. #food #coffee #weekend",
        "Sunday reset: laundry, a long walk, and absolutely no alarms. #slowmornings #weekend",
        "The market had the first good tomatoes of the season. Dinner is sorted. #food #marketday #homecooking",
        "Trying to run five slow kilometres without checking my watch. Progress. #running #wellness",
        "A new playlist for the train home. Warm guitars and rainy windows. #music #commute",
        "The city looks different when you take the long way home. #city #street #goldenhour",
        "Finished my third book this month. Taking recommendations for the next one. #books #bookclub",
        "A small ceramic bowl, slightly wonky, entirely mine. #ceramics #handmade #smalljoys",
        "Yoga in the park before work. The pigeons were unimpressed. #yoga #morning",
        "Coast path, salty air, and a very good sandwich. #coast #hike #weekend",
        "Trying a new sourdough starter. Day three and it is alive. #baking #homecooking",
        "The light in the kitchen at 5pm is doing all the work. #photography #goldenhour",
        "A quiet museum afternoon. One room, one painting, twenty minutes. #art #museum",
        "Finally fixed the squeaky bike brake. Small wins. #cycling #weekend",
        "Street food night: tacos, lime, and a queue worth joining. #streetfood #food #tacotuesday",
        "The trail was muddy, the view was clear, the tea was hot. #hike #mountains #trailtime",
        "Vinyl find of the week. The cover alone was worth it. #music #vinyl #city",
        "Plant corner update: everyone is thriving except the fern. #plantparent #smalljoys",
        "A slow coffee and a notebook. No big plans, just ideas. #coffee #cozy",
        "Architecture walk: doorways, balconies, and a lot of looking up. #architecture #city #design",
        "Book club picked a short one this month. We still talked for two hours. #books #bookclub",
        "Sunset from the bus stop. Sometimes the commute pays you back. #sunset #city",
        "First swim of the season. Cold, bright, unforgettable. #swim #coast #freshair",
        "Made a big pot of soup and froze half. Future me says thanks. #recipe #homecooking",
        "A sketchbook page a day keeps the overthinking away. Mostly. #art #sketchbook",
        "Weekend plan: market, walk, nap, repeat. #weekend #marketday #slowmornings",
        "The best flat white in town is in a tiny shop with three seats. #coffee #city",
        "Found a vintage jacket with a perfect worn-in collar. #vintage #marketday",
        "A short run turned into a long walk because the sky was too good. #running #sunset",
        "Ceramics class: handles are harder than they look. #ceramics #handmade",
        "Dinner was a fridge raid that somehow became a favourite. #recipe #homecooking",
        "Morning pages, one page, no pressure. #wellness #slowmornings",
        "The dog met a horse today. Both were very polite. #weekend #smalljoys",
        "A city walk with no destination and a camera. Perfect afternoon. #citywalk #photography",
        "Trying to learn one new song on the guitar. My neighbours are patient. #music #practice",
        "Farmers' market flowers are the cheapest way to change a room. #marketday #smalljoys",
        "A very serious taste test of three local bakeries. Results soon. #food #baking",
        "The library had the exact book I needed. Serendipity. #books #library",
        "Sunrise run, then coffee, then a nap. A complete weekend. #running #coffee #weekend",
        "New trail, old boots, happy legs. #hike #trailtime #freshair",
        "A bowl of noodles and a window seat. That is the whole plan. #food #city",
        "Trying to take one photo every day this month. Day twelve. #photography #daily",
        "The garden is finally doing the thing. Tiny green everything. #plantparent #garden",
        "A rainy afternoon, a big mug, and a very long playlist. #cozy #music #rain",
        "Found a quiet courtyard behind a busy street. #city #architecture #smalljoys",
        "Yoga teacher said to soften. I am still working on it. #yoga #wellness",
        "Homemade flatbreads. The kitchen is a flour cloud. #baking #recipe",
        "The coast in winter is underrated. Fewer people, better light. #coast #winter #photography",
        "A museum day with a sketchbook instead of a phone. #art #museum #sketchbook",
        "Cycled to the next town for lunch. The hills were rude. #cycling #food",
        "A new coffee spot opened downstairs. This is dangerous. #coffee #city",
        "Bookshop haul: two novels and a cookbook I will definitely use. #books #food",
        "The sunset lasted exactly long enough to forget the time. #sunset #goldenhour",
        "A tiny vase for a tiny bunch of wildflowers. #ceramics #smalljoys",
        "Street photography is mostly waiting and then noticing. #photography #street",
        "Taco night with too many toppings and no regrets. #food #tacotuesday",
        "A long bath, a short book, an early night. #cozy #books #wellness",
        "The mountain was in cloud all morning, then cleared for five minutes. #mountains #hike",
        "A market stall with perfect peaches and a very persuasive owner. #marketday #food",
        "Trying a no-phone walk. I noticed three new shops and one cat. #wellness #citywalk",
        "A new album on repeat while I clean the flat. #music #cozy",
        "The best part of running is stopping. And the pastry after. #running #food",
        "A slow Sunday breakfast: eggs, toast, and the good jam. #brunch #slowmornings",
        "The architecture tour was two hours of looking up. #architecture #city",
        "Found a little gallery showing local printmakers. #art #design #city",
        "The garden gave us more courgettes than we can eat. Recipes welcome. #garden #recipe",
        "A vintage market find: a lamp that works and a story attached. #vintage #marketday",
        "Swim, sauna, soup. The northern wellness trifecta. #swim #wellness",
        "A train window, a notebook, and three hours of nothing to do. #travel #cozy",
        "The city at 6am belongs to runners and bakers. #city #running #baking",
        "A tiny gig in a tiny room. The best kind of loud. #music #city",
        "Reading in the park until the light goes. #books #weekend",
        "A new trail loop with a swimming spot halfway. #hike #swim #trailtime",
        "Coffee, crossword, people-watching. A perfect hour. #coffee #city",
        "Trying to make the perfect roast potatoes. Getting closer. #recipe #homecooking",
        "The pottery studio smelled like rain and clay. #ceramics #smalljoys",
        "A photo walk with one lens and no plan. #photography #citywalk",
        "Sunday farmers' market: flowers, bread, and a new cheese. #marketday #food #weekend",
        "The sunset reflected in every window on the street. #sunset #city #goldenhour",
        "A short yoga flow before bed. Better than doomscrolling. #yoga #wellness",
        "Book club is really a snack club with a reading problem. #books #brunch",
        "The first proper autumn walk. Crisp air and crunchy leaves. #hike #autumn",
        "A quiet day, a good book, and absolutely nowhere to be. #cozy #books #weekend"
    };

    private static final String[] REPLIES = {
        "That cardamom bun looks dangerous. Sending directions please.",
        "The long way home is always the right call. #city",
        "Adding this to my weekend list. #weekend",
        "Day three is the magic number for starters. Keep going!",
        "That light is unreal. What time was this? #photography",
        "I need the soup recipe. Looks perfect for this weather.",
        "The polite dog and horse update made my day.",
        "Three bakeries is the kind of research I support.",
        "The fern will recover. They always do. #plantparent",
        "A no-phone walk sounds like exactly what I need.",
        "Those flatbreads look incredible. Flour cloud is a lifestyle.",
        "The five-minute clearing is the mountain's way of saying hi.",
        "I am stealing the market, walk, nap plan. #weekend",
        "That jacket was meant to be yours. #vintage",
        "The coast in winter is the best-kept secret. #coast",
        "Please share the playlist. Rainy window music is a genre.",
        "The tiny gallery sounds lovely. Where is it? #art",
        "Roast potatoes are a lifelong project. Respect.",
        "The city at 6am is a different place entirely. #city",
        "A swimming spot halfway is elite trail design. #hike",
        "That sunset photo belongs on a wall. #goldenhour",
        "Book club with snacks is the only book club. #books",
        "The vintage lamp story needs a follow-up post.",
        "Tiny gigs are the best gigs. #music",
        "The garden courgette problem is a good problem. #garden",
        "Coffee and a crossword is a perfect hour, agreed. #coffee",
        "That bowl is beautiful. Wonky is a feature. #ceramics",
        "The trail muddy boot photo is very relatable. #hike",
        "A train window and a notebook is my favourite kind of travel. #travel",
        "The first swim of the season is always a shock. #swim",
        "Those peaches look like they belong in a painting. #food",
        "The library serendipity is real. #books",
        "A sketchbook instead of a phone is a great idea. #art",
        "The potatoes look close. Maybe a little more heat next time.",
        "That courtyard is a hidden gem. Thanks for sharing. #city",
        "Sunday reset with no alarms is the dream. #slowmornings"
    };

    private static final String[] VIDEO_CAPTIONS = {
        "Golden hour on the ridge. Sound on for the wind. #hike #sunset",
        "A moment of calm from the coast path. #coast #weekend",
        "A tiny clip from this morning's market. #market #streetfood",
        "POV: the last light before the city lights up. #city #goldenhour",
        "Slow morning, fresh coffee, no notifications. #coffee #slowmornings",
        "The trail was steep but the view was worth it. #mountains #trailtime",
        "Waves, gulls, and a very good sandwich. #coast #swim",
        "A little reel from the ceramics studio. #ceramics #handmade"
    };

    private static final String[] USERNAMES = {
        "demo", "alice", "bob", "carol", "dave", "emma", "farah", "gia", "hugo",
        "iris", "jamal", "kira", "leo", "maya", "nico", "olivia", "priya", "quinn",
        "ravi", "sara", "tom", "uma"
    };

    private static final String[] BIOS = {
        "Your friendly neighbourhood demo account. Here for the chats and the good vibes.",
        "Weekend hiker, coffee snob, and lover of small-town bakeries.",
        "Music collector, amateur cook, and chronic playlist maker.",
        "Yoga teacher, plant parent, and sunrise chaser.",
        "Cyclist, street-food fan, and weekend photographer.",
        "Bookshop wanderer and tea enthusiast.",
        "Travel writer collecting sunsets and train tickets.",
        "Home cook sharing easy recipes and market finds.",
        "Trail runner, map nerd, and cold-water swimmer.",
        "Ceramics hobbyist and slow-living optimist.",
        "Jazz lover, vinyl digger, and espresso tinkerer.",
        "Illustrator sketching city corners and cafe windows.",
        "Football fan, dog walker, and weekend camper.",
        "Food photographer chasing golden-hour light.",
        "Architecture fan and urban wanderer.",
        "Gardener, baker, and proud cat person.",
        "Book club host and poetry doodler.",
        "Surfer, ocean lover, and taco critic.",
        "Street photographer and spicy-food enthusiast.",
        "Pilates, podcasts, and perfect flat whites.",
        "History buff and museum rambler.",
        "Fashion thrifter and vintage treasure hunter."
    };

    private static final String[] FOLLOWS = {
        "demo:alice,bob,carol,farah,gia,maya,ravi,sara",
        "alice:demo,carol,emma,farah,hugo,olivia,priya",
        "bob:demo,alice,dave,jamal,leo,quinn,tom",
        "carol:alice,emma,iris,olivia,sara,uma",
        "dave:bob,farah,hugo,jamal,leo,ravi",
        "emma:alice,carol,iris,olivia,priya,tom",
        "farah:alice,dave,gia,maya,nico,quinn,ravi",
        "gia:demo,bob,dave,maya,olivia",
        "hugo:alice,dave,farah,leo,quinn",
        "iris:carol,emma,kira,olivia,uma",
        "jamal:bob,dave,kira,leo,tom",
        "kira:iris,jamal,maya,nico,uma",
        "leo:bob,dave,hugo,jamal,quinn,tom",
        "maya:demo,dave,farah,gia,kira,ravi",
        "nico:dave,farah,kira,tom,uma",
        "olivia:alice,carol,emma,gia,iris",
        "priya:alice,emma,olivia,tom",
        "quinn:dave,farah,hugo,leo,ravi",
        "ravi:demo,dave,farah,maya,quinn",
        "sara:alice,carol,olivia,priya",
        "tom:bob,emma,jamal,leo,nico,priya",
        "uma:carol,iris,kira,nico"
    };

    private DemoDataSeeder() {
        // utility class
    }

    /**
     * Seeds or replaces demo data when the version marker requires it.
     *
     * @param services wired application services
     * @return true when data was (re)seeded
     */
    public static boolean seedIfNeeded(AppServices services) {
        Path marker = services.dataDirectory().resolve(MARKER_FILE);
        int current = readVersion(marker);
        boolean hasUsers = services.auth.userCount() > 0;
        if (current >= SEED_VERSION && hasUsers) {
            return false;
        }
        if (hasUsers) {
            services.resetDemoData();
        }
        seed(services);
        try {
            FileStore.writeLines(marker, List.of(Integer.toString(SEED_VERSION)));
        } catch (IOException e) {
            throw new IllegalStateException("Could not write seed marker " + marker, e);
        }
        return true;
    }

    /**
     * Creates the demo community. Call {@link #seedIfNeeded(AppServices)} from
     * production code; this method assumes an empty data store.
     *
     * @param services wired application services
     */
    public static void seed(AppServices services) {
        long now = System.currentTimeMillis();
        Random random = new Random(20_261_204L);
        List<User> users = registerUsers(services);
        createFollows(services, users);
        List<Post> topLevel = createPosts(services, users, now, random);
        topLevel.addAll(seedMedia(services, users, now, random));
        createReplies(services, users, topLevel, now, random);
        createReposts(services, users, topLevel, random);
        createLikes(services, users, topLevel, random);
    }

    private static List<User> registerUsers(AppServices services) {
        List<User> users = new ArrayList<>();
        for (int i = 0; i < USERNAMES.length; i++) {
            String username = USERNAMES[i];
            String password = switch (username) {
                case "demo" -> "demo123";
                case "alice" -> "alice123";
                case "bob" -> "bob123";
                default -> "password123";
            };
            User user = services.auth.register(username, password, null);
            services.auth.updateBio(user.id(), BIOS[i]);
            users.add(user);
        }
        return users;
    }

    private static void createFollows(AppServices services, List<User> users) {
        for (String line : FOLLOWS) {
            int colon = line.indexOf(':');
            String follower = line.substring(0, colon);
            for (String target : line.substring(colon + 1).split(",")) {
                services.auth.toggleFollow(userByName(users, follower).id(), target.trim());
            }
        }
    }

    private static List<Post> createPosts(AppServices services, List<User> users, long now,
                                          Random random) {
        List<Post> posts = new ArrayList<>();
        for (int i = 0; i < BASE_POST_COUNT; i++) {
            User author = users.get(i % users.size());
            long createdAt;
            if (i < 24) {
                createdAt = now - minutes(random, 5, 1_200);
            } else {
                createdAt = now - minutes(random, 1_200, 10_000);
            }
            Post post = services.postService.seedPost(author.id(), BASE_POSTS[i], null, createdAt);
            posts.add(post);
        }
        return posts;
    }

    private static void createReplies(AppServices services, List<User> users, List<Post> topLevel,
                                      long now, Random random) {
        for (int i = 0; i < REPLIES.length; i++) {
            Post parent = topLevel.get(random.nextInt(topLevel.size()));
            User author = users.get(random.nextInt(users.size()));
            if (author.id().equals(parent.authorId())) {
                author = users.get((users.indexOf(author) + 1) % users.size());
            }
            long createdAt = Math.min(now - 60_000L,
                    parent.createdAt() + minutes(random, 10, 360));
            services.postService.seedPost(author.id(), REPLIES[i], parent.id(), createdAt);
        }
    }

    private static void createReposts(AppServices services, List<User> users,
                                      List<Post> topLevel, Random random) {
        int created = 0;
        int attempts = 0;
        while (created < 18 && attempts < 200) {
            attempts++;
            Post original = topLevel.get(random.nextInt(topLevel.size()));
            User reposter = users.get(random.nextInt(users.size()));
            if (reposter.id().equals(original.authorId())) {
                continue;
            }
            if (services.postRepository().findRepost(reposter.id(), original.id()).isPresent()) {
                continue;
            }
            services.postService.seedRepost(reposter.id(), original.id(),
                    System.currentTimeMillis() - minutes(random, 5, 600));
            created++;
        }
    }

    private static void createLikes(AppServices services, List<User> users, List<Post> posts,
                                    Random random) {
        for (int i = 0; i < posts.size(); i++) {
            Post post = posts.get(i);
            int likes = i < 24 ? random.nextInt(5) + 1 : random.nextInt(5);
            java.util.Set<String> likers = new java.util.HashSet<>();
            for (int j = 0; j < likes; j++) {
                User liker = users.get(random.nextInt(users.size()));
                if (!liker.id().equals(post.authorId()) && likers.add(liker.id())) {
                    services.postService.toggleLike(liker.id(), post.id());
                }
            }
        }
    }

    private static List<Post> seedMedia(AppServices services, List<User> users, long now,
                                        Random random) {
        List<Post> created = new ArrayList<>();
        Path seed = services.seedMediaDirectory();
        if (seed == null || !Files.isDirectory(seed)) {
            System.out.println(" No seed-media directory found. Seeded text only.");
            System.out.println(" Add MP4 clips to seed-media/ and photos to seed-media/images/,");
            System.out.println(" then delete data/seed.version to import them.");
            return created;
        }
        List<Path> videos = filesWithExtension(seed, ".mp4");
        int videoIndex = 0;
        for (Path video : videos) {
            if (videoIndex >= VIDEO_CAPTIONS.length) {
                break;
            }
            try {
                MediaStore.StoredVideo stored = services.mediaStore.importSeedVideo(video);
                User author = users.get((videoIndex + 6) % users.size());
                long createdAt = now - minutes(random, 20, 2_400);
                created.add(services.postService.seedPostWithMedia(author.id(),
                        VIDEO_CAPTIONS[videoIndex], null, createdAt, stored.id(),
                        stored.durationMs(), stored.sizeBytes(), List.of()));
                videoIndex++;
            } catch (IOException | RuntimeException e) {
                System.out.println(" Skipped seed video " + video.getFileName() + ": "
                        + e.getMessage());
            }
        }
        Path imageDirectory = seed.resolve("images");
        if (!Files.isDirectory(imageDirectory)) {
            System.out.println(" No seed-media/images directory found. Seeded without photos.");
            return created;
        }
        List<Path> images = filesWithExtension(imageDirectory, ".jpg", ".jpeg", ".png", ".webp");
        int imageIndex = 0;
        while (imageIndex < images.size()) {
            List<String> ids = new ArrayList<>();
            String caption = null;
            String prefix = imagePrefix(images.get(imageIndex));
            while (imageIndex < images.size() && ids.size() < MediaStore.MAX_IMAGES
                    && imagePrefix(images.get(imageIndex)).equals(prefix)) {
                Path image = images.get(imageIndex);
                try {
                    MediaStore.StoredImage stored = services.mediaStore.importSeedImage(image);
                    ids.add(stored.id());
                    if (caption == null) {
                        caption = imageCaption(image.getFileName().toString());
                    }
                } catch (IOException | RuntimeException e) {
                    System.out.println(" Skipped seed image " + image.getFileName() + ": "
                            + e.getMessage());
                }
                imageIndex++;
            }
            if (ids.isEmpty()) {
                continue;
            }
            User author = users.get((created.size() + 13) % users.size());
            long createdAt = now - minutes(random, 30, 3_000);
            created.add(services.postService.seedPostWithMedia(author.id(), caption, null,
                    createdAt, null, 0L, 0L, ids));
        }
        if (videos.isEmpty() && images.isEmpty()) {
            System.out.println(" No .mp4 or image files found in seed-media. Seeded text only.");
        }
        return created;
    }

    private static String imagePrefix(Path image) {
        String name = image.getFileName().toString().toLowerCase(Locale.ROOT);
        int separator = name.indexOf('-');
        if (separator <= 0) {
            separator = name.lastIndexOf('.');
        }
        return separator <= 0 ? name : name.substring(0, separator);
    }

    private static String imageCaption(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        if (name.contains("sunset") || name.contains("golden")) {
            return "Sunset colours doing their thing.\nNo filter needed. #sunset #goldenhour";
        }
        if (name.contains("coffee") || name.contains("cafe")) {
            return "A quiet coffee before the day starts.\nThe best kind of morning. #coffee #slowmornings";
        }
        if (name.contains("trail") || name.contains("hike") || name.contains("mountain")) {
            return "Fresh air and a muddy pair of boots.\nWorth every step. #hike #trailtime";
        }
        if (name.contains("food") || name.contains("market") || name.contains("recipe")) {
            return "Market haul turned into dinner.\nSimple, fresh, delicious. #food #homecooking";
        }
        if (name.contains("city") || name.contains("street")) {
            return "City corners at golden hour.\nAlways something to notice. #city #street";
        }
        if (name.contains("book") || name.contains("read")) {
            return "Current stack and a free afternoon.\nNo plans, just pages. #books #cozy";
        }
        if (name.contains("yoga") || name.contains("wellness")) {
            return "A slow stretch to close the day.\nBreathe in, breathe out. #yoga #wellness";
        }
        if (name.contains("art") || name.contains("sketch")) {
            return "Sketchbook pages from this week.\nTrying to loosen up. #art #sketchbook";
        }
        return "A small moment worth keeping.\nGlad I stopped to look. #smalljoys #weekend";
    }

    private static List<Path> filesWithExtension(Path directory, String... extensions) {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> entries = Files.list(directory)) {
            entries.filter(Files::isRegularFile).forEach(path -> {
                String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                for (String extension : extensions) {
                    if (name.endsWith(extension)) {
                        files.add(path);
                        break;
                    }
                }
            });
        } catch (IOException e) {
            return files;
        }
        files.sort(java.util.Comparator.comparing(path -> path.getFileName().toString()));
        return files;
    }

    private static User userByName(List<User> users, String username) {
        for (User user : users) {
            if (user.username().equalsIgnoreCase(username)) {
                return user;
            }
        }
        throw new IllegalStateException("Unknown seed user " + username);
    }

    private static long minutes(Random random, int minimum, int maximum) {
        int value = minimum + random.nextInt(Math.max(1, maximum - minimum + 1));
        return value * 60_000L;
    }

    private static int readVersion(Path marker) {
        try {
            List<String> lines = FileStore.readLines(marker);
            for (String line : lines) {
                if (!line.isBlank() && !line.startsWith("#")) {
                    return Integer.parseInt(line.trim());
                }
            }
        } catch (IOException | NumberFormatException ignored) {
            // Missing or unreadable markers mean "seed from scratch".
        }
        return 0;
    }
}
