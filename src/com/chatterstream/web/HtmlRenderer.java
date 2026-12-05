package com.chatterstream.web;

import com.chatterstream.model.Notification;
import com.chatterstream.model.Post;
import com.chatterstream.model.User;
import com.chatterstream.service.AppServices;
import com.chatterstream.service.FeedService;
import com.chatterstream.service.NotificationService;
import com.chatterstream.service.SearchService;
import com.chatterstream.service.TrendingService;
import com.chatterstream.util.HtmlEscaper;
import com.chatterstream.util.TimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Server-side HTML renderer.
 *
 * <p>All HTML and CSS is generated in Java; there is no JavaScript anywhere in
 * the application. Every piece of untrusted content is escaped before it is
 * inserted into the document, and post bodies use
 * {@link HtmlEscaper#escapeAndLinkify(String)} which linkifies only after
 * escaping.</p>
 */
public final class HtmlRenderer {

    private static final String[] AVATAR_COLORS = {
            "#5b5bd6", "#0d9488", "#c2410c", "#be185d", "#1d4ed8",
            "#7c3aed", "#047857", "#b45309"
    };

    private final AppServices services;

    /**
     * Creates a renderer bound to the service container.
     *
     * @param services application services
     */
    public HtmlRenderer(AppServices services) {
        this.services = services;
    }

    /**
     * Renders a complete page with navbar, feed column and sidebar.
     *
     * @param ctx request context
     * @param title document title
     * @param active active navigation key
     * @param content main column HTML
     * @return complete document
     */
    public String page(RequestContext ctx, String title, String active, String content) {
        StringBuilder html = new StringBuilder(24_000);
        html.append("<!doctype html><html lang=\"en\"><head>")
                .append("<meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>").append(HtmlEscaper.escape(title))
                .append(" &middot; Chatter Stream</title>")
                .append("<style>").append(CSS).append("</style></head><body>")
                .append(navbar(ctx, active))
                .append("<div class=\"layout\"><main class=\"main\">")
                .append(flash(ctx))
                .append(content)
                .append("</main>")
                .append(sidebar(ctx))
                .append("</div>")
                .append("<footer class=\"site-footer\">Chatter Stream &middot; Java 17 &middot; "
                        + "No frameworks &middot; <a href=\"/health\">status</a></footer>")
                .append("</body></html>");
        return html.toString();
    }

    /**
     * Renders the global or following home feed.
     *
     * @param ctx request context
     * @param feed page data
     * @param following whether this is the following feed
     * @return HTML
     */
    public String home(RequestContext ctx, FeedService.FeedPage feed, boolean following) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"feed-head\"><div><h1>")
                .append(following ? "Following" : "Home")
                .append("</h1><p class=\"muted\">")
                .append(following
                        ? "Chats from people you follow, newest first."
                        : "The latest from the whole community, newest first.")
                .append("</p></div></div>")
                .append(feedTabs(following));
        if (ctx.isLoggedIn()) {
            body.append(composer(ctx, "/post", null, "What's happening?"));
        } else {
            body.append("<section class=\"card join-card\"><h2>Join the conversation</h2>")
                    .append("<p class=\"muted\">Create a free account to post, reply, like and "
                            + "follow.</p><div class=\"row\">")
                    .append("<a class=\"btn btn-primary\" href=\"/register\">Create account</a>")
                    .append("<a class=\"btn btn-ghost\" href=\"/login\">Log in</a></div></section>");
        }
        body.append(feedList(ctx, feed, following
                ? "No chats here yet. Follow a few people from the sidebar."
                : "No chats yet. Be the first to say hello."));
        body.append(pagination(feed, following ? "/following" : "/"));
        return page(ctx, following ? "Following" : "Home", following ? "following" : "home",
                body.toString());
    }

    /**
     * Renders a conversation thread.
     *
     * @param ctx request context
     * @param items root plus replies in chronological order
     * @return HTML
     */
    public String thread(RequestContext ctx, List<FeedService.FeedItem> items) {
        FeedService.FeedItem root = items.get(0);
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"thread-nav\"><a href=\"/\">&larr; Back to feed</a></div>")
                .append("<h1 class=\"page-title\">Conversation</h1>")
                .append("<div class=\"thread-root\">").append(postCard(ctx, root)).append("</div>");
        if (ctx.isLoggedIn()) {
            body.append(composer(ctx, "/post", root.display().id(),
                    "Write a reply to @" + root.author().username() + "..."));
        } else {
            body.append("<p class=\"login-hint\"><a href=\"/login\">Log in</a> to join the "
                    + "conversation.</p>");
        }
        int replies = Math.max(0, items.size() - 1);
        body.append("<h2 class=\"section-title\">").append(replies)
                .append(replies == 1 ? " reply" : " replies").append("</h2>");
        if (replies == 0) {
            body.append("<div class=\"empty\">No replies yet. Start the conversation.</div>");
        } else {
            body.append("<div class=\"thread-replies\">");
            for (int i = 1; i < items.size(); i++) {
                body.append("<div class=\"thread-reply\">")
                        .append(postCard(ctx, items.get(i))).append("</div>");
            }
            body.append("</div>");
        }
        return page(ctx, "Conversation", "home", body.toString());
    }

    /**
     * Renders the login or registration page.
     *
     * @param ctx request context
     * @param mode {@code login} or {@code register}
     * @param error validation error or {@code null}
     * @param username previously entered username
     * @return HTML
     */
    public String auth(RequestContext ctx, String mode, String error, String username) {
        boolean register = "register".equals(mode);
        StringBuilder body = new StringBuilder();
        body.append("<a class=\"auth-brand\" href=\"/\">Chatter<span>Stream</span></a>")
                .append("<section class=\"card auth-card\"><h1>")
                .append(register ? "Create your account" : "Welcome back")
                .append("</h1><p class=\"auth-tagline\">")
                .append(register
                        ? "Pick a username, choose a password, and start chatting."
                        : "Log in to post, follow people and read notifications.")
                .append("</p>");
        if (error != null && !error.isBlank()) {
            body.append("<div class=\"alert alert-error\">")
                    .append(HtmlEscaper.escape(error)).append("</div>");
        }
        body.append("<form method=\"post\" action=\"/").append(mode).append("\" class=\"stack\">")
                .append(ctx.csrfField())
                .append("<label>Username")
                .append("<input name=\"username\" value=\"")
                .append(HtmlEscaper.escapeAttribute(username == null ? "" : username))
                .append("\" autocomplete=\"username\" minlength=\"3\" maxlength=\"20\" required ")
                .append("placeholder=\"3-20 letters, numbers, underscore\"></label>")
                .append("<label>Password")
                .append("<input type=\"password\" name=\"password\" autocomplete=\"")
                .append(register ? "new-password" : "current-password")
                .append("\" minlength=\"6\" maxlength=\"128\" required ")
                .append("placeholder=\"At least 6 characters\"></label>");
        if (register) {
            body.append("<label>Confirm password")
                    .append("<input type=\"password\" name=\"confirm\" autocomplete=\"new-password\" ")
                    .append("minlength=\"6\" maxlength=\"128\" required ")
                    .append("placeholder=\"Repeat your password\"></label>");
        }
        body.append("<button class=\"btn btn-primary btn-block\" type=\"submit\">")
                .append(register ? "Create account" : "Log in").append("</button></form>");
        if (register) {
            body.append("<p class=\"switch-link\">Already have an account? ")
                    .append("<a href=\"/login\">Log in</a></p>");
        } else {
            body.append("<p class=\"switch-link\">New to Chatter Stream? ")
                    .append("<a href=\"/register\">Create an account</a></p>")
                    .append("<div class=\"demo-note\"><strong>Demo login</strong> "
                            + "<code>demo</code> / <code>demo123</code></div>");
        }
        body.append("</section>");
        return authPage(ctx, register ? "Create account" : "Log in", body.toString());
    }

    private String authPage(RequestContext ctx, String title, String content) {
        return "<!doctype html><html lang=\"en\"><head>"
                + "<meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + HtmlEscaper.escape(title) + " &middot; Chatter Stream</title>"
                + "<style>" + CSS + "</style></head><body class=\"auth-page\">"
                + "<main class=\"auth-shell\">" + flash(ctx) + content + "</main>"
                + "</body></html>";
    }

    /**
     * Renders a user profile.
     *
     * @param ctx request context
     * @param profileUser profile owner
     * @param feed that user's posts
     * @param following whether the viewer follows the owner
     * @param videosOnly true for the profile's video tab
     * @return HTML
     */
    public String profile(RequestContext ctx, User profileUser, FeedService.FeedPage feed,
                          boolean following, boolean videosOnly) {
        boolean owner = ctx.isLoggedIn()
                && ctx.currentUser().id().equals(profileUser.id());
        int posts = services.postService.countByAuthor(profileUser.id());
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"card profile-head\">")
                .append("<div class=\"profile-top\">")
                .append(avatar(profileUser.username(), "avatar avatar-xl"))
                .append("<div class=\"profile-identity\"><h1>@")
                .append(HtmlEscaper.escape(profileUser.username())).append("</h1>")
                .append("<p class=\"bio\">")
                .append(profileUser.bio().isBlank()
                        ? "<span class=\"muted\">No bio yet.</span>"
                        : HtmlEscaper.escapeAndLinkify(profileUser.bio()))
                .append("</p></div></div>")
                .append("<div class=\"stats\">")
                .append(stat(posts, "chats")).append(stat(profileUser.followerCount(), "followers"))
                .append(stat(profileUser.followingCount(), "following"))
                .append("</div><div class=\"profile-actions\">");
        if (!ctx.isLoggedIn()) {
            body.append("<a class=\"btn btn-ghost\" href=\"/login\">Log in to follow</a>");
        } else if (!owner) {
            String label = following ? "Unfollow" : "Follow";
            body.append("<form method=\"post\" action=\"/u/")
                    .append(HtmlEscaper.escapeAttribute(profileUser.username()))
                    .append("/follow\">").append(ctx.csrfField())
                    .append("<input type=\"hidden\" name=\"next\" value=\"")
                    .append(HtmlEscaper.escapeAttribute(ctx.returnPath())).append("\">")
                    .append("<button class=\"btn ")
                    .append(following ? "btn-ghost" : "btn-primary")
                    .append("\" type=\"submit\">").append(label).append("</button></form>");
        }
        body.append("</div>");
        if (owner) {
            body.append("<details class=\"bio-editor\"><summary>Edit bio</summary>")
                    .append("<form method=\"post\" action=\"/u/")
                    .append(HtmlEscaper.escapeAttribute(profileUser.username()))
                    .append("/bio\" class=\"stack\">").append(ctx.csrfField())
                    .append("<label>Bio<textarea name=\"bio\" maxlength=\"160\" rows=\"3\" ")
                    .append("placeholder=\"Tell people about yourself\">")
                    .append(HtmlEscaper.escape(profileUser.bio())).append("</textarea></label>")
                    .append("<div class=\"row\"><button class=\"btn btn-primary\" ")
                    .append("type=\"submit\">Save bio</button>")
                    .append("<span class=\"hint\">Max 160 characters</span></div></form></details>");
        }
        String base = "/u/" + HtmlEscaper.escapeAttribute(profileUser.username());
        body.append("</section>")
                .append("<nav class=\"tabs\" aria-label=\"Profile sections\">")
                .append("<a class=\"tab").append(videosOnly ? "" : " active")
                .append("\" href=\"").append(base).append("\">Chats</a>")
                .append("<a class=\"tab").append(videosOnly ? " active" : "")
                .append("\" href=\"").append(base).append("/videos\">Videos</a></nav>")
                .append("<h2 class=\"section-title\">")
                .append(videosOnly ? "Videos" : "Chats").append("</h2>")
                .append(feedList(ctx, feed, videosOnly
                        ? "This user has not posted a video yet."
                        : "This user has not posted yet."))
                .append(pagination(feed, base + (videosOnly ? "/videos" : "")));
        return page(ctx, "@" + profileUser.username(), "", body.toString());
    }

    /**
     * Renders the edit-post form.
     *
     * @param ctx request context
     * @param post post being edited
     * @return HTML
     */
    public String editPost(RequestContext ctx, Post post) {
        StringBuilder body = new StringBuilder();
        body.append("<section class=\"card auth-card\"><h1>Edit chat</h1>")
                .append("<p class=\"muted\">Editing marks the chat as edited. ")
                .append("Media cannot be swapped after posting.</p>");
        if (post.hasVideo()) {
            body.append("<div class=\"edit-media\"><video controls preload=\"metadata\" playsinline ")
                    .append("src=\"/media/").append(HtmlEscaper.escapeAttribute(post.videoId()))
                    .append("\"></video><span class=\"duration-badge\">")
                    .append(duration(post.videoDurationMs())).append("</span>")
                    .append("<span class=\"hint\">Video stays attached to this chat.</span></div>");
        }
        if (post.hasImages()) {
            body.append("<div class=\"edit-media\"><div class=\"media-grid count-")
                    .append(post.imageIds().size()).append("\">");
            for (String imageId : post.imageIds()) {
                body.append("<img src=\"/img/").append(HtmlEscaper.escapeAttribute(imageId))
                        .append("\" alt=\"Attached photo\" loading=\"lazy\">");
            }
            body.append("</div><span class=\"hint\">Photos stay attached to this chat.</span></div>");
        }
        body.append("<form method=\"post\" action=\"/post/")
                .append(HtmlEscaper.escapeAttribute(post.id())).append("/edit\" class=\"stack\">")
                .append(ctx.csrfField())
                .append("<label>Content<textarea name=\"content\" maxlength=\"280\" rows=\"5\"")
                .append(post.hasMedia() ? "" : " required").append(">")
                .append(HtmlEscaper.escape(post.content())).append("</textarea></label>")
                .append("<div class=\"row\"><button class=\"btn btn-primary\" type=\"submit\">")
                .append("Save changes</button><a class=\"btn btn-ghost\" href=\"/post/")
                .append(HtmlEscaper.escapeAttribute(post.id())).append("\">Cancel</a>")
                .append("<span class=\"hint\">Max 280 characters</span></div></form></section>");
        return page(ctx, "Edit chat", "home", body.toString());
    }

    /**
     * Renders the search results page.
     *
     * @param ctx request context
     * @param results search results
     * @return HTML
     */
    public String search(RequestContext ctx, SearchService.SearchResults results) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"feed-head\"><div><h1>Search</h1><p class=\"muted\">")
                .append(results.query().isEmpty()
                        ? "Find people, chats and hashtags."
                        : "Results for &ldquo;" + HtmlEscaper.escape(results.query())
                                + "&rdquo;")
                .append("</p></div></div>");
        if (results.query().isEmpty()) {
            body.append("<div class=\"empty\">Type a username, a word from a chat, or a "
                    + "hashtag in the search box above.</div>");
            return page(ctx, "Search", "", body.toString());
        }
        body.append("<section class=\"card\"><h2 class=\"section-title tight\">People</h2>");
        if (results.users().isEmpty()) {
            body.append("<p class=\"muted\">No matching people.</p>");
        } else {
            body.append("<div class=\"people-list\">");
            for (User user : results.users()) {
                body.append("<div class=\"person\">")
                        .append(avatar(user.username(), "avatar avatar-sm"))
                        .append("<div class=\"person-info\"><a href=\"/u/")
                        .append(HtmlEscaper.escapeAttribute(user.username())).append("\">@")
                        .append(HtmlEscaper.escape(user.username())).append("</a>")
                        .append("<span class=\"muted\">")
                        .append(HtmlEscaper.escape(truncate(user.bio(), 80)))
                        .append("</span></div></div>");
            }
            body.append("</div>");
        }
        body.append("</section>");
        if (!results.tags().isEmpty()) {
            body.append("<section class=\"card\"><h2 class=\"section-title tight\">Hashtags</h2>")
                    .append("<div class=\"tag-cloud\">");
            for (TrendingService.TagCount tag : results.tags()) {
                body.append("<a class=\"tag-chip\" href=\"/tag/")
                        .append(HtmlEscaper.escapeAttribute(tag.tag())).append("\">#")
                        .append(HtmlEscaper.escape(tag.tag())).append("<span>")
                        .append(tag.count()).append("</span></a>");
            }
            body.append("</div></section>");
        }
        body.append("<h2 class=\"section-title\">Chats</h2>");
        if (results.posts().isEmpty()) {
            body.append("<div class=\"empty\">No chats matched. Try a different word.</div>");
        } else {
            body.append("<div class=\"feed\">");
            for (FeedService.FeedItem item : results.posts()) {
                body.append(postCard(ctx, item));
            }
            body.append("</div>");
        }
        return page(ctx, "Search", "", body.toString());
    }

    /**
     * Renders a hashtag feed.
     *
     * @param ctx request context
     * @param tag normalised tag
     * @param feed page
     * @return HTML
     */
    public String tag(RequestContext ctx, String tag, FeedService.FeedPage feed) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"feed-head\"><div><h1>#")
                .append(HtmlEscaper.escape(tag)).append("</h1><p class=\"muted\">")
                .append(feed.totalItems()).append(feed.totalItems() == 1 ? " chat" : " chats")
                .append(" using this hashtag.</p></div></div>")
                .append(feedList(ctx, feed, "No chats use this hashtag yet."))
                .append(pagination(feed, "/tag/" + tag));
        return page(ctx, "#" + tag, "", body.toString());
    }

    /**
     * Renders the six-section explore page.
     *
     * @param ctx request context
     * @param reels latest video posts
     * @param photos latest photo posts
     * @param latest latest posts
     * @param trends trending tags
     * @param groups curated hashtag groups
     * @param suggestions people to follow
     * @return HTML
     */
    public String explore(RequestContext ctx, FeedService.FeedPage reels,
                          FeedService.FeedPage photos, FeedService.FeedPage latest,
                          List<TrendingService.TagCount> trends,
                          Map<String, List<String>> groups, List<User> suggestions) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"feed-head\"><div><h1>Explore</h1><p class=\"muted\">")
                .append("Fresh videos, photos, people and hashtags from the community.")
                .append("</p></div></div>");

        body.append("<section class=\"card explore-section\"><div class=\"section-head\">")
                .append("<h2>Trending now</h2><span class=\"muted small\">Last 24 hours</span>")
                .append("</div><div class=\"tag-cloud\">");
        if (trends.isEmpty()) {
            body.append("<span class=\"muted\">No trends yet.</span>");
        } else {
            for (TrendingService.TagCount trend : trends) {
                body.append("<a class=\"tag-chip\" href=\"/tag/")
                        .append(HtmlEscaper.escapeAttribute(trend.tag())).append("\">#")
                        .append(HtmlEscaper.escape(trend.tag())).append("<span>")
                        .append(trend.count()).append("</span></a>");
            }
        }
        body.append("</div></section>");

        body.append("<section class=\"card explore-section\"><div class=\"section-head\">")
                .append("<h2>Reels</h2><a class=\"section-link\" href=\"/reels\">")
                .append("Open reels &rarr;</a></div>");
        if (reels.isEmpty()) {
            body.append("<p class=\"muted\">No videos yet. Add an MP4 to a chat to start.</p>");
        } else {
            body.append("<div class=\"explore-reels\">");
            for (FeedService.FeedItem item : reels.items()) {
                body.append("<a class=\"explore-reel\" href=\"/post/")
                        .append(HtmlEscaper.escapeAttribute(item.display().id())).append("\">")
                        .append("<video src=\"/media/")
                        .append(HtmlEscaper.escapeAttribute(item.display().videoId()))
                        .append("\" preload=\"metadata\" muted playsinline></video>")
                        .append("<span class=\"duration-badge\">")
                        .append(duration(item.display().videoDurationMs())).append("</span>")
                        .append("<span class=\"explore-reel-user\">@")
                        .append(HtmlEscaper.escape(item.author().username())).append("</span></a>");
            }
            body.append("</div>");
        }
        body.append("</section>");

        body.append("<section class=\"card explore-section\"><div class=\"section-head\">")
                .append("<h2>Photo highlights</h2><span class=\"muted small\">")
                .append("Tap a photo to open it</span></div>");
        if (photos.isEmpty()) {
            body.append("<p class=\"muted\">No photos yet. Add a JPEG, PNG or WebP image.</p>");
        } else {
            body.append("<div class=\"explore-photos\">");
            int shown = 0;
            for (FeedService.FeedItem item : photos.items()) {
                for (String imageId : item.display().imageIds()) {
                    if (shown >= 12) {
                        break;
                    }
                    body.append("<a class=\"explore-photo\" href=\"/photo/")
                            .append(HtmlEscaper.escapeAttribute(imageId)).append("\">")
                            .append("<img src=\"/img/")
                            .append(HtmlEscaper.escapeAttribute(imageId))
                            .append("\" alt=\"Photo by @")
                            .append(HtmlEscaper.escapeAttribute(item.author().username()))
                            .append("\" loading=\"lazy\"></a>");
                    shown++;
                }
            }
            body.append("</div>");
        }
        body.append("</section>");

        body.append("<section class=\"card explore-section\"><h2>Hashtag groups</h2>")
                .append("<div class=\"hashtag-groups\">");
        for (Map.Entry<String, List<String>> group : groups.entrySet()) {
            body.append("<div class=\"hashtag-group\"><h3>")
                    .append(HtmlEscaper.escape(group.getKey())).append("</h3>")
                    .append("<div class=\"tag-cloud\">");
            for (String tag : group.getValue()) {
                body.append("<a class=\"tag-chip\" href=\"/tag/")
                        .append(HtmlEscaper.escapeAttribute(tag)).append("\">#")
                        .append(HtmlEscaper.escape(tag)).append("<span>")
                        .append(services.trending.count(tag)).append("</span></a>");
            }
            body.append("</div></div>");
        }
        body.append("</div></section>");

        body.append("<section class=\"card explore-section\"><h2>People to follow</h2>")
                .append("<div class=\"people-list\">");
        if (suggestions.isEmpty()) {
            body.append("<p class=\"muted\">No suggestions right now.</p>");
        } else {
            for (User user : suggestions) {
                body.append("<div class=\"person\">")
                        .append(avatar(user.username(), "avatar avatar-sm"))
                        .append("<div class=\"person-info\"><a href=\"/u/")
                        .append(HtmlEscaper.escapeAttribute(user.username())).append("\">@")
                        .append(HtmlEscaper.escape(user.username())).append("</a>")
                        .append("<span class=\"muted\">")
                        .append(HtmlEscaper.escape(truncate(user.bio(), 90)))
                        .append("</span></div></div>");
            }
        }
        body.append("</div></section>");

        body.append("<section class=\"card explore-section\"><h2>Latest from the community</h2>")
                .append(feedList(ctx, latest, "No chats yet."))
                .append("</section>");
        return page(ctx, "Explore", "explore", body.toString());
    }

    /**
     * Renders the scroll-snap reels player.
     *
     * @param ctx request context
     * @param feed five videos per page
     * @return HTML
     */
    public String reels(RequestContext ctx, FeedService.FeedPage feed) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"feed-head\"><div><h1>Reels</h1><p class=\"muted\">")
                .append("Short videos from the community, five per page.")
                .append("</p></div></div>");
        if (feed.isEmpty()) {
            body.append("<div class=\"empty\">No reels yet. Upload an MP4 to a chat to "
                    + "start the reel.</div>");
        } else {
            body.append("<div class=\"reels\">");
            for (FeedService.FeedItem item : feed.items()) {
                Post post = item.display();
                body.append("<article class=\"reel\"><header class=\"reel-head\">")
                        .append(avatar(item.author().username(), "avatar avatar-sm"))
                        .append("<div><a href=\"/u/")
                        .append(HtmlEscaper.escapeAttribute(item.author().username()))
                        .append("\">@").append(HtmlEscaper.escape(item.author().username()))
                        .append("</a><span class=\"muted small\"> &middot; ")
                        .append(TimeFormatter.relative(post.createdAt()))
                        .append("</span></div></header>")
                        .append("<div class=\"reel-video\"><video controls preload=\"metadata\" ")
                        .append("playsinline src=\"/media/")
                        .append(HtmlEscaper.escapeAttribute(post.videoId())).append("\">")
                        .append("</video><span class=\"duration-badge\">")
                        .append(duration(post.videoDurationMs())).append("</span></div>");
                if (!post.content().isBlank()) {
                    body.append("<p class=\"reel-caption\">")
                            .append(HtmlEscaper.escapeAndLinkify(post.content())).append("</p>");
                }
                body.append("<div class=\"reel-actions\"><a class=\"action\" href=\"/post/")
                        .append(HtmlEscaper.escapeAttribute(post.id())).append("\">")
                        .append("&#128172; Open chat</a>")
                        .append("<span class=\"action muted\">&#9829; ")
                        .append(item.likeCount()).append("</span></div></article>");
            }
            body.append("</div>");
        }
        body.append(pagination(feed, "/reels"));
        return page(ctx, "Reels", "reels", body.toString());
    }

    /**
     * Renders one photo with its post context.
     *
     * @param ctx request context
     * @param item post containing the image
     * @param imageId selected image
     * @return HTML
     */
    public String photo(RequestContext ctx, FeedService.FeedItem item, String imageId) {
        Post post = item.display();
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"thread-nav\"><a href=\"/post/")
                .append(HtmlEscaper.escapeAttribute(post.id()))
                .append("\">&larr; Back to chat</a></div>")
                .append("<section class=\"card photo-page\"><div class=\"photo-author\">")
                .append(avatar(item.author().username(), "avatar avatar-sm"))
                .append("<div><a href=\"/u/")
                .append(HtmlEscaper.escapeAttribute(item.author().username())).append("\">@")
                .append(HtmlEscaper.escape(item.author().username())).append("</a>")
                .append("<span class=\"muted small\"> &middot; ")
                .append(TimeFormatter.relative(post.createdAt())).append("</span></div></div>")
                .append("<div class=\"photo-large\"><img src=\"/img/")
                .append(HtmlEscaper.escapeAttribute(imageId))
                .append("\" alt=\"Photo by @")
                .append(HtmlEscaper.escapeAttribute(item.author().username()))
                .append("\"></div>");
        if (!post.content().isBlank()) {
            body.append("<p class=\"photo-caption\">")
                    .append(HtmlEscaper.escapeAndLinkify(post.content())).append("</p>");
        }
        if (post.imageIds().size() > 1) {
            body.append("<div class=\"photo-thumbs\">");
            for (String other : post.imageIds()) {
                body.append("<a class=\"photo-thumb").append(other.equals(imageId)
                                ? " active" : "").append("\" href=\"/photo/")
                        .append(HtmlEscaper.escapeAttribute(other)).append("\"><img src=\"/img/")
                        .append(HtmlEscaper.escapeAttribute(other))
                        .append("\" alt=\"Photo thumbnail\" loading=\"lazy\"></a>");
            }
            body.append("</div>");
        }
        body.append("<div class=\"row\"><a class=\"btn btn-primary\" href=\"/post/")
                .append(HtmlEscaper.escapeAttribute(post.id()))
                .append("\">View conversation</a><a class=\"btn btn-ghost\" href=\"/explore\">")
                .append("Back to explore</a></div></section>");
        return page(ctx, "Photo", "explore", body.toString());
    }

    private static String duration(long milliseconds) {
        long totalSeconds = Math.max(0L, (milliseconds + 500L) / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return minutes + ":" + (seconds < 10 ? "0" : "") + seconds;
    }

    /**
     * Renders the notification centre.
     *
     * @param ctx request context
     * @param views notifications with actor and post details
     * @param unread unread count
     * @return HTML
     */
    public String notifications(RequestContext ctx, List<NotificationService.NotificationView> views,
                                int unread) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"feed-head\"><div><h1>Notifications</h1><p class=\"muted\">")
                .append(unread == 0 ? "You're all caught up." : unread + " unread")
                .append("</p></div>");
        if (unread > 0) {
            body.append("<form method=\"post\" action=\"/notifications/read\">")
                    .append(ctx.csrfField())
                    .append("<button class=\"btn btn-ghost\" type=\"submit\">")
                    .append("Mark all as read</button></form>");
        }
        body.append("</div>");
        if (views.isEmpty()) {
            body.append("<div class=\"empty\">No notifications yet. Likes, replies, mentions "
                    + "and new followers will appear here.</div>");
        } else {
            body.append("<div class=\"notification-list\">");
            for (NotificationService.NotificationView view : views) {
                Notification n = view.notification();
                body.append("<article class=\"notification")
                        .append(n.isRead() ? "" : " unread").append("\">")
                        .append(avatar(view.actor().username(), "avatar avatar-sm"))
                        .append("<div class=\"notification-body\"><p>")
                        .append(notificationText(view))
                        .append("</p><span class=\"muted small\">")
                        .append(TimeFormatter.relative(n.createdAt()))
                        .append("</span></div></article>");
            }
            body.append("</div>");
        }
        return page(ctx, "Notifications", "notifications", body.toString());
    }

    /**
     * Renders a friendly error page.
     *
     * @param ctx request context
     * @param status HTTP status code
     * @param message user-facing message
     * @return HTML
     */
    public String error(RequestContext ctx, int status, String message) {
        String title = status == 404 ? "Page not found" : "Something went wrong";
        String body = "<section class=\"card error-card\"><div class=\"error-code\">"
                + status + "</div><h1>" + HtmlEscaper.escape(title) + "</h1>"
                + "<p class=\"muted\">" + HtmlEscaper.escape(message) + "</p>"
                + "<div class=\"row\"><a class=\"btn btn-primary\" href=\"/\">Back to home</a>"
                + "<a class=\"btn btn-ghost\" href=\"/search\">Search</a></div></section>";
        return page(ctx, title, "", body);
    }

    private String navbar(RequestContext ctx, String active) {
        User user = ctx.currentUser();
        StringBuilder nav = new StringBuilder();
        nav.append("<header class=\"topbar\"><div class=\"nav-inner\">")
                .append("<a class=\"brand\" href=\"/\">Chatter<span>Stream</span></a>")
                .append("<form class=\"nav-search\" action=\"/search\" method=\"get\" role=\"search\">")
                .append("<input type=\"search\" name=\"q\" maxlength=\"100\" placeholder=\"Search\" ")
                .append("aria-label=\"Search Chatter Stream\" value=\"")
                .append(HtmlEscaper.escapeAttribute(ctx.query("q"))).append("\">")
                .append("<button class=\"btn btn-ghost btn-small\" type=\"submit\">Go</button></form>")
                .append("<nav class=\"nav-links\" aria-label=\"Main navigation\">")
                .append(navLink("/", "Home", "home", active))
                .append(navLink("/following", "Following", "following", active))
                .append(navLink("/explore", "Explore", "explore", active))
                .append(navLink("/reels", "Reels", "reels", active));
        if (user != null) {
            int unread = services.notificationService.unreadCount(user.id());
            nav.append("<a class=\"nav-link")
                    .append("notifications".equals(active) ? " active" : "")
                    .append("\" href=\"/notifications\">Notifications");
            if (unread > 0) {
                nav.append("<span class=\"badge\">").append(unread > 99 ? "99+" : unread)
                        .append("</span>");
            }
            nav.append("</a>")
                    .append(navLink("/u/" + user.username(), "@" + user.username(), "profile", active))
                    .append("<form method=\"post\" action=\"/logout\" class=\"inline\">")
                    .append(ctx.csrfField())
                    .append("<button class=\"nav-link nav-button\" type=\"submit\">Log out</button>")
                    .append("</form>");
        } else {
            nav.append(navLink("/login", "Log in", "login", active))
                    .append("<a class=\"btn btn-primary btn-small\" href=\"/register\">Sign up</a>");
        }
        nav.append("</nav></div></header>");
        return nav.toString();
    }

    private String sidebar(RequestContext ctx) {
        StringBuilder aside = new StringBuilder("<aside class=\"sidebar\">");
        aside.append("<section class=\"card sidebar-card\"><h2>Trending now</h2>")
                .append("<p class=\"muted small\">Top hashtags in the last 24 hours</p>");
        List<TrendingService.TagCount> trends = services.trending.topTags(5);
        if (trends.isEmpty()) {
            aside.append("<p class=\"muted\">No trends yet.</p>");
        } else {
            aside.append("<ol class=\"trending\">");
            for (TrendingService.TagCount trend : trends) {
                aside.append("<li><a href=\"/tag/")
                        .append(HtmlEscaper.escapeAttribute(trend.tag())).append("\">#")
                        .append(HtmlEscaper.escape(trend.tag())).append("</a><span>")
                        .append(trend.count()).append(trend.count() == 1 ? " chat" : " chats")
                        .append("</span></li>");
            }
            aside.append("</ol>");
        }
        aside.append("</section>");
        if (ctx.isLoggedIn()) {
            List<User> suggestions = services.feeds.suggestUsers(ctx.currentUser().id(), 3);
            aside.append("<section class=\"card sidebar-card\"><h2>Who to follow</h2>");
            if (suggestions.isEmpty()) {
                aside.append("<p class=\"muted\">You already follow everyone here.</p>");
            } else {
                for (User suggestion : suggestions) {
                    aside.append("<div class=\"suggest-row\">")
                            .append(avatar(suggestion.username(), "avatar avatar-sm"))
                            .append("<div class=\"suggest-info\"><a href=\"/u/")
                            .append(HtmlEscaper.escapeAttribute(suggestion.username())).append("\">@")
                            .append(HtmlEscaper.escape(suggestion.username())).append("</a>")
                            .append("<span class=\"muted small\">")
                            .append(HtmlEscaper.escape(truncate(suggestion.bio(), 46)))
                            .append("</span></div>")
                            .append("<form method=\"post\" action=\"/u/")
                            .append(HtmlEscaper.escapeAttribute(suggestion.username()))
                            .append("/follow\">").append(ctx.csrfField())
                            .append("<input type=\"hidden\" name=\"next\" value=\"")
                            .append(HtmlEscaper.escapeAttribute(ctx.returnPath())).append("\">")
                            .append("<button class=\"btn btn-ghost btn-small\" type=\"submit\">")
                            .append("Follow</button></form></div>");
                }
            }
            aside.append("</section>");
        } else {
            aside.append("<section class=\"card sidebar-card\"><h2>New here?</h2>")
                    .append("<p class=\"muted\">Chatter Stream is a tiny, fast microblogging "
                            + "community built with pure Java.</p>")
                    .append("<a class=\"btn btn-primary btn-block\" href=\"/register\">")
                    .append("Create an account</a></section>");
        }
        aside.append("<section class=\"sidebar-note\"><p>Built with JDK HttpServer, NIO files "
                + "and PBKDF2. No JavaScript, no dependencies.</p></section>");
        aside.append("</aside>");
        return aside.toString();
    }

    private String flash(RequestContext ctx) {
        SessionManager.Flash flash = ctx.consumeFlash();
        if (flash == null) {
            return "";
        }
        String type = "success".equals(flash.type()) ? "success" : "error";
        return "<div class=\"alert alert-" + type + "\" role=\"status\">"
                + HtmlEscaper.escape(flash.message()) + "</div>";
    }

    private String feedTabs(boolean following) {
        return "<nav class=\"tabs\" aria-label=\"Feeds\">"
                + "<a class=\"tab" + (following ? "" : " active") + "\" href=\"/\">Global</a>"
                + "<a class=\"tab" + (following ? " active" : "") + "\" href=\"/following\">"
                + "Following</a></nav>";
    }

    private String feedList(RequestContext ctx, FeedService.FeedPage feed, String emptyMessage) {
        if (feed.isEmpty()) {
            return "<div class=\"empty\">" + HtmlEscaper.escape(emptyMessage) + "</div>";
        }
        StringBuilder list = new StringBuilder("<div class=\"feed\">");
        for (FeedService.FeedItem item : feed.items()) {
            list.append(postCard(ctx, item));
        }
        return list.append("</div>").toString();
    }

    private String postCard(RequestContext ctx, FeedService.FeedItem item) {
        StringBuilder card = new StringBuilder();
        Post display = item.display();
        card.append("<article class=\"card post");
        if (item.reposter() != null) {
            card.append(" repost-card");
        }
        card.append("\">");
        if (item.reposter() != null) {
            card.append("<div class=\"repost-banner\">&#8635; Reposted by <a href=\"/u/")
                    .append(HtmlEscaper.escapeAttribute(item.reposter().username())).append("\">@")
                    .append(HtmlEscaper.escape(item.reposter().username())).append("</a></div>");
        }
        card.append("<header class=\"post-head\">")
                .append("<a href=\"/u/").append(HtmlEscaper.escapeAttribute(item.author().username()))
                .append("\" class=\"avatar-link\">")
                .append(avatar(item.author().username(), "avatar")).append("</a>")
                .append("<div class=\"post-meta\"><div class=\"post-name\"><a href=\"/u/")
                .append(HtmlEscaper.escapeAttribute(item.author().username())).append("\">@")
                .append(HtmlEscaper.escape(item.author().username())).append("</a>")
                .append("<a class=\"post-time\" href=\"/post/")
                .append(HtmlEscaper.escapeAttribute(item.display().id()))
                .append("\" title=\"").append(HtmlEscaper.escapeAttribute(
                        TimeFormatter.absolute(item.display().createdAt()))).append("\">")
                .append(TimeFormatter.relative(item.display().createdAt())).append("</a>");
        if (item.display().isEdited()) {
            card.append("<span class=\"edited\">edited</span>");
        }
        card.append("</div>");
        if (item.replyToUsername() != null) {
            card.append("<div class=\"replying\">Replying to <a href=\"/u/")
                    .append(HtmlEscaper.escapeAttribute(item.replyToUsername())).append("\">@")
                    .append(HtmlEscaper.escape(item.replyToUsername())).append("</a></div>");
        }
        card.append("</div></header>");
        if (!display.content().isBlank()) {
            card.append("<div class=\"post-content\">")
                    .append(HtmlEscaper.escapeAndLinkify(display.content()))
                    .append("</div>");
        }
        if (display.hasVideo()) {
            card.append("<div class=\"post-video\"><video controls preload=\"metadata\" ")
                    .append("playsinline src=\"/media/")
                    .append(HtmlEscaper.escapeAttribute(display.videoId()))
                    .append("\" aria-label=\"Video by @")
                    .append(HtmlEscaper.escapeAttribute(item.author().username()))
                    .append("\"></video><span class=\"duration-badge\">")
                    .append(duration(display.videoDurationMs())).append("</span></div>");
        }
        if (display.hasImages()) {
            card.append("<div class=\"media-grid count-")
                    .append(display.imageIds().size()).append("\">");
            for (String imageId : display.imageIds()) {
                card.append("<a href=\"/photo/")
                        .append(HtmlEscaper.escapeAttribute(imageId))
                        .append("\"><img src=\"/img/")
                        .append(HtmlEscaper.escapeAttribute(imageId))
                        .append("\" alt=\"Photo by @")
                        .append(HtmlEscaper.escapeAttribute(item.author().username()))
                        .append("\" loading=\"lazy\"></a>");
            }
            card.append("</div>");
        }
        card.append("<div class=\"post-actions\">");

        card.append("<form method=\"post\" action=\"/post/")
                .append(HtmlEscaper.escapeAttribute(item.actionId())).append("/like\" class=\"inline\">")
                .append(ctx.csrfField())
                .append("<input type=\"hidden\" name=\"next\" value=\"")
                .append(HtmlEscaper.escapeAttribute(ctx.returnPath())).append("\">")
                .append("<button class=\"action")
                .append(item.likedByViewer() ? " liked" : "")
                .append("\" type=\"submit\" aria-label=\"Like\">&#9829; ")
                .append(item.likeCount()).append("</button></form>")
                .append("<a class=\"action\" href=\"/post/")
                .append(HtmlEscaper.escapeAttribute(item.actionId())).append("\" ")
                .append("aria-label=\"Reply\">&#128172; ").append(item.replyCount()).append("</a>");
        if (item.canRepost()) {
            if (item.alreadyReposted()) {
                card.append("<span class=\"action reposted\">&#8635; Reposted ")
                        .append(item.repostCount()).append("</span>");
            } else {
                card.append("<form method=\"post\" action=\"/post/")
                        .append(HtmlEscaper.escapeAttribute(item.actionId()))
                        .append("/repost\" class=\"inline\">").append(ctx.csrfField())
                        .append("<input type=\"hidden\" name=\"next\" value=\"")
                        .append(HtmlEscaper.escapeAttribute(ctx.returnPath())).append("\">")
                        .append("<button class=\"action\" type=\"submit\" aria-label=\"Repost\">")
                        .append("&#8635; ").append(item.repostCount()).append("</button></form>");
            }
        } else {
            card.append("<span class=\"action muted\">&#8635; ").append(item.repostCount())
                    .append("</span>");
        }
        if (item.canEdit()) {
            card.append("<a class=\"action\" href=\"/post/")
                    .append(HtmlEscaper.escapeAttribute(item.post().id())).append("/edit\">Edit</a>");
        }
        if (item.canDelete()) {
            card.append("<form method=\"post\" action=\"/post/")
                    .append(HtmlEscaper.escapeAttribute(item.post().id()))
                    .append("/delete\" class=\"inline\">").append(ctx.csrfField())
                    .append("<button class=\"action danger\" type=\"submit\">")
                    .append(item.post().isRepost() ? "Undo repost" : "Delete").append("</button></form>");
        }
        card.append("</div></article>");
        return card.toString();
    }

    private String composer(RequestContext ctx, String action, String parentId, String placeholder) {
        StringBuilder form = new StringBuilder();
        form.append("<section class=\"card composer\"><form method=\"post\" action=\"")
                .append(action).append("\" enctype=\"multipart/form-data\">")
                .append(ctx.csrfField());
        if (parentId != null) {
            form.append("<input type=\"hidden\" name=\"parentId\" value=\"")
                    .append(HtmlEscaper.escapeAttribute(parentId)).append("\">");
        }
        form.append("<label class=\"sr-only\" for=\"composer-content\">Chat content</label>")
                .append("<textarea id=\"composer-content\" name=\"content\" maxlength=\"280\" ")
                .append("rows=\"3\" ").append(parentId == null ? "" : "required ")
                .append("placeholder=\"")
                .append(HtmlEscaper.escapeAttribute(placeholder)).append("\"></textarea>");
        if (parentId == null) {
            form.append("<div class=\"composer-media\">")
                    .append("<label class=\"file-field\"><span>Video</span>")
                    .append("<input type=\"file\" name=\"video\" accept=\"video/mp4\">")
                    .append("<small>MP4, 50 MB max, under 3 minutes</small></label>")
                    .append("<label class=\"file-field\"><span>Photos</span>")
                    .append("<input type=\"file\" name=\"images\" multiple ")
                    .append("accept=\"image/jpeg,image/png,image/webp\">")
                    .append("<small>JPEG, PNG or WebP, 8 MB each, up to 4</small></label>")
                    .append("</div>");
        }
        form.append("<div class=\"composer-row\"><span class=\"hint\">Max 280 characters")
                .append(parentId == null ? " &middot; text is optional with media" : "")
                .append("</span>")
                .append("<button class=\"btn btn-primary\" type=\"submit\">")
                .append(parentId == null ? "Post chat" : "Post reply").append("</button>")
                .append("</div></form></section>");
        return form.toString();
    }

    private String pagination(FeedService.FeedPage feed, String base) {
        StringBuilder nav = new StringBuilder("<nav class=\"pagination\" aria-label=\"Pagination\">");
        if (feed.hasPrevious()) {
            nav.append("<a class=\"page-link\" href=\"").append(HtmlEscaper.escapeAttribute(base))
                    .append("?page=").append(feed.page() - 1).append("\">Previous</a>");
        } else {
            nav.append("<span class=\"page-link disabled\">Previous</span>");
        }
        nav.append("<span class=\"page-info\">Page ").append(feed.page()).append(" of ")
                .append(feed.totalPages()).append(" &middot; ").append(feed.totalItems())
                .append(feed.totalItems() == 1 ? " chat" : " chats").append("</span>");
        if (feed.hasNext()) {
            nav.append("<a class=\"page-link\" href=\"").append(HtmlEscaper.escapeAttribute(base))
                    .append("?page=").append(feed.page() + 1).append("\">Next</a>");
        } else {
            nav.append("<span class=\"page-link disabled\">Next</span>");
        }
        return nav.append("</nav>").toString();
    }

    private String notificationText(NotificationService.NotificationView view) {
        String actor = "<a href=\"/u/" + HtmlEscaper.escapeAttribute(view.actor().username())
                + "\">@" + HtmlEscaper.escape(view.actor().username()) + "</a>";
        String postLink = view.post() == null
                ? "your chat"
                : "<a href=\"/post/" + HtmlEscaper.escapeAttribute(view.post().id())
                        + "\">your chat</a>";
        return switch (view.notification().type()) {
            case LIKE -> actor + " liked " + postLink + ".";
            case REPLY -> actor + " replied to " + postLink + ".";
            case MENTION -> actor + " mentioned you in " + postLink + ".";
            case FOLLOW -> actor + " followed you.";
        };
    }

    private String avatar(String username, String cssClass) {
        String initial = username == null || username.isEmpty()
                ? "?"
                : username.substring(0, 1).toUpperCase();
        int colorIndex = Math.abs(username == null ? 0 : username.toLowerCase().hashCode())
                % AVATAR_COLORS.length;
        return "<span class=\"" + cssClass + "\" style=\"background:"
                + AVATAR_COLORS[colorIndex] + "\" aria-hidden=\"true\">"
                + HtmlEscaper.escape(initial) + "</span>";
    }

    private String stat(int value, String label) {
        return "<div class=\"stat\"><strong>" + value + "</strong><span>"
                + HtmlEscaper.escape(label) + "</span></div>";
    }

    private String navLink(String href, String label, String key, String active) {
        return "<a class=\"nav-link" + (key.equals(active) ? " active" : "") + "\" href=\""
                + HtmlEscaper.escapeAttribute(href) + "\">" + HtmlEscaper.escape(label) + "</a>";
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max) + "...";
    }

    private static final String CSS = """
            :root{
              --bg:#f4f5fb;--card:#ffffff;--ink:#171827;--muted:#6b7280;--line:#e5e7f0;
              --brand:#5b5bd6;--brand-dark:#4545c4;--brand-soft:#eeeeff;--danger:#b42318;
              --ok:#067647;--radius:18px;--shadow:0 8px 28px rgba(23,24,39,.06);
            }
            *{box-sizing:border-box}
            html{scroll-behavior:smooth}
            body{margin:0;background:
              radial-gradient(circle at 12% -10%,#e7e7ff 0,transparent 38%),
              radial-gradient(circle at 92% 0,#dff7f2 0,transparent 34%),var(--bg);
              color:var(--ink);font-family:"Segoe UI",system-ui,-apple-system,BlinkMacSystemFont,
              "Helvetica Neue",Arial,sans-serif;line-height:1.55;min-height:100vh}
            a{color:var(--brand);text-decoration:none}
            a:hover{text-decoration:underline}
            button,input,textarea{font:inherit}
            :focus-visible{outline:3px solid #b9b9ff;outline-offset:2px}
            .topbar{position:sticky;top:0;z-index:20;background:rgba(255,255,255,.9);
              backdrop-filter:blur(12px);border-bottom:1px solid var(--line)}
            .nav-inner{max-width:1040px;margin:0 auto;display:flex;align-items:center;
              gap:14px;padding:10px 18px;flex-wrap:wrap}
            .brand{font-size:1.3rem;font-weight:800;letter-spacing:-.03em;color:var(--ink)}
            .brand span{color:var(--brand)}
            .nav-search{display:flex;gap:6px;flex:1 1 210px;max-width:330px}
            .nav-search input{width:100%;padding:9px 14px;border:1px solid var(--line);
              border-radius:999px;background:#f7f8fc;color:var(--ink)}
            .nav-search input:focus{background:#fff;border-color:#b9b9ff}
            .nav-links{display:flex;align-items:center;gap:4px;flex-wrap:wrap;margin-left:auto}
            .nav-link{padding:8px 10px;border-radius:10px;color:#3f4152;font-weight:600;
              font-size:.93rem;border:0;background:none;cursor:pointer;display:inline-flex;
              align-items:center;gap:5px}
            .nav-link:hover{background:var(--brand-soft);text-decoration:none;color:var(--brand-dark)}
            .nav-link.active{background:var(--brand-soft);color:var(--brand-dark)}
            .nav-button{font-weight:600}
            .badge{background:var(--brand);color:#fff;border-radius:999px;padding:0 6px;
              font-size:.68rem;line-height:1.6;min-width:18px;text-align:center}
            .layout{max-width:1040px;margin:24px auto 0;display:grid;
              grid-template-columns:minmax(0,1fr) 310px;gap:24px;padding:0 18px;align-items:start}
            .main{min-width:0}
            .sidebar{position:sticky;top:78px;display:flex;flex-direction:column;gap:16px}
            .sidebar-card{padding:18px}
            .sidebar-card h2{font-size:1rem;margin:0 0 4px}
            .sidebar-card .small{margin:0 0 12px}
            .card{background:var(--card);border:1px solid var(--line);border-radius:var(--radius);
              box-shadow:var(--shadow)}
            .feed-head{display:flex;justify-content:space-between;align-items:flex-start;gap:14px;
              margin-bottom:14px;flex-wrap:wrap}
            .feed-head h1,.page-title{margin:0;font-size:1.55rem;letter-spacing:-.03em}
            .feed-head p{margin:2px 0 0}
            .muted{color:var(--muted)}
            .small{font-size:.82rem}
            .hint{color:var(--muted);font-size:.8rem}
            .tabs{display:flex;gap:4px;border-bottom:1px solid var(--line);margin-bottom:14px}
            .tab{padding:9px 14px;font-weight:700;color:var(--muted);border-bottom:2px solid transparent}
            .tab:hover{text-decoration:none;color:var(--ink)}
            .tab.active{color:var(--brand);border-bottom-color:var(--brand)}
            .feed{display:flex;flex-direction:column;gap:12px}
            .post{padding:16px 18px;transition:border-color .15s,transform .15s}
            .post:hover{border-color:#cfd0e4}
            .repost-banner{font-size:.8rem;font-weight:700;color:#0f766e;background:#ecfdf9;
              border:1px solid #ccfbf1;border-radius:999px;padding:4px 10px;display:inline-block;
              margin-bottom:10px}
            .post-head{display:flex;gap:11px;align-items:flex-start}
            .avatar-link{flex:0 0 auto}
            .avatar{width:44px;height:44px;border-radius:50%;display:inline-flex;align-items:center;
              justify-content:center;color:#fff;font-weight:800;font-size:1.05rem;flex:0 0 auto;
              box-shadow:inset 0 0 0 2px rgba(255,255,255,.25)}
            .avatar-sm{width:34px;height:34px;font-size:.9rem}
            .avatar-xl{width:78px;height:78px;font-size:1.8rem}
            .post-meta{min-width:0;flex:1}
            .post-name{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
            .post-name a{font-weight:800;color:var(--ink)}
            .post-name a:hover{color:var(--brand)}
            .post-time{font-weight:500;color:var(--muted);font-size:.82rem}
            .edited{font-size:.72rem;color:#92400e;background:#fef3c7;border-radius:999px;
              padding:1px 7px;font-weight:600}
            .replying{font-size:.8rem;color:var(--muted);margin-top:1px}
            .post-content{margin:10px 0 0 55px;font-size:1rem;overflow-wrap:anywhere}
            .hashtag,.mention{font-weight:600}
            .post-actions{display:flex;align-items:center;gap:8px;flex-wrap:wrap;
              margin:12px 0 0 55px}
            .action{border:0;background:none;color:var(--muted);padding:5px 9px;border-radius:9px;
              cursor:pointer;font-size:.86rem;font-weight:600;display:inline-flex;align-items:center;
              gap:4px;font-family:inherit;text-decoration:none}
            .action:hover{background:#f1f2f9;color:var(--ink);text-decoration:none}
            .action.liked{color:#d6336c;background:#fff0f6}
            .action.danger{color:var(--danger)}
            .action.danger:hover{background:#fef3f2}
            .action.reposted{color:var(--ok)}
            .inline{display:inline-flex;align-items:center;margin:0}
            .composer{padding:16px 18px;margin-bottom:16px}
            .composer textarea,.stack textarea{border:1px solid var(--line);border-radius:14px;
              padding:12px 14px;resize:vertical;background:#fafbff;color:var(--ink);width:100%}
            .composer textarea:focus,.stack textarea:focus{background:#fff;border-color:#b9b9ff}
            .composer-row{display:flex;justify-content:space-between;align-items:center;gap:12px;
              margin-top:10px;flex-wrap:wrap}
            .btn{display:inline-flex;align-items:center;justify-content:center;gap:6px;
              border-radius:999px;border:1px solid transparent;padding:9px 17px;font-weight:700;
              cursor:pointer;font-size:.9rem;transition:background .15s,color .15s,border-color .15s;
              text-decoration:none}
            .btn:hover{text-decoration:none}
            .btn-primary{background:var(--brand);color:#fff}
            .btn-primary:hover{background:var(--brand-dark);color:#fff}
            .btn-ghost{background:#fff;border-color:var(--line);color:#3f4152}
            .btn-ghost:hover{background:#f7f7ff;border-color:#d4d4f5;color:var(--brand-dark)}
            .btn-small{padding:6px 12px;font-size:.82rem}
            .btn-block{width:100%}
            .btn:disabled{opacity:.5;cursor:not-allowed}
            .join-card{padding:22px;margin-bottom:16px}
            .join-card h2{margin:0 0 4px}
            .row{display:flex;gap:10px;align-items:center;flex-wrap:wrap}
            .alert{padding:12px 16px;border-radius:14px;margin-bottom:16px;font-weight:600;
              border:1px solid}
            .alert-success{background:#ecfdf3;border-color:#abefc6;color:var(--ok)}
            .alert-error{background:#fef3f2;border-color:#fecdca;color:var(--danger)}
            .empty{padding:38px 24px;text-align:center;color:var(--muted);background:#fff;
              border:1px dashed #d9dbea;border-radius:var(--radius);margin-bottom:16px}
            .pagination{display:flex;align-items:center;justify-content:space-between;gap:10px;
              margin:18px 0 8px;flex-wrap:wrap}
            .page-link{padding:8px 14px;border:1px solid var(--line);border-radius:999px;
              background:#fff;font-weight:600;font-size:.85rem;color:#3f4152}
            .page-link:hover{text-decoration:none;border-color:#b9b9ff;color:var(--brand-dark)}
            .page-link.disabled{color:#b0b3c2;background:#f8f8fc}
            .page-info{color:var(--muted);font-size:.83rem}
            .section-title{font-size:1.1rem;margin:22px 0 12px;letter-spacing:-.02em}
            .section-title.tight{margin-top:0}
            .trending{list-style:none;margin:0;padding:0;display:flex;flex-direction:column;gap:9px}
            .trending li{display:flex;justify-content:space-between;gap:8px;align-items:baseline}
            .trending a{font-weight:800;color:var(--ink)}
            .trending a:hover{color:var(--brand)}
            .trending span{color:var(--muted);font-size:.77rem}
            .suggest-row{display:flex;align-items:center;gap:9px;padding:8px 0;
              border-bottom:1px solid #f1f2f8}
            .suggest-row:last-child{border-bottom:0}
            .suggest-info{min-width:0;flex:1;display:flex;flex-direction:column}
            .suggest-info a{font-weight:800;color:var(--ink);font-size:.88rem}
            .suggest-info span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
            .suggest-row form{margin:0}
            .sidebar-note{font-size:.76rem;color:var(--muted);padding:0 6px}
            .site-footer{max-width:1040px;margin:34px auto 26px;padding:0 18px;color:var(--muted);
              font-size:.78rem;text-align:center}
            .auth-card{padding:28px;max-width:540px;margin:0 auto}
            .auth-card h1{margin:0 0 4px;font-size:1.5rem;letter-spacing:-.03em}
            .auth-card>p{margin-top:0}
            .stack{display:flex;flex-direction:column;gap:14px;margin-top:18px}
            .stack label{display:flex;flex-direction:column;gap:6px;font-weight:700;font-size:.88rem}
            .stack input{border:1px solid var(--line);border-radius:12px;padding:10px 13px;
              background:#fafbff;color:var(--ink);width:100%}
            .stack input:focus{background:#fff;border-color:#b9b9ff}
            .switch-link{text-align:center;margin:18px 0 0;color:var(--muted);font-size:.9rem}
            .demo-note{margin-top:14px;background:#f7f7ff;border:1px solid #e2e2fb;
              border-radius:12px;padding:9px 12px;font-size:.82rem;text-align:center;color:#4b4d63}
            .demo-note code{background:#fff;border:1px solid var(--line);padding:1px 6px;
              border-radius:6px;color:var(--brand-dark);font-weight:700}
            .profile-head{padding:24px}
            .profile-top{display:flex;gap:18px;align-items:center;flex-wrap:wrap}
            .profile-identity{min-width:0}
            .profile-identity h1{margin:0;font-size:1.55rem;letter-spacing:-.03em}
            .bio{margin:4px 0 0;max-width:520px;overflow-wrap:anywhere}
            .stats{display:flex;gap:24px;margin:18px 0 0;padding-top:16px;
              border-top:1px solid #f1f2f8;flex-wrap:wrap}
            .stat{display:flex;flex-direction:column;line-height:1.3}
            .stat strong{font-size:1.15rem}
            .stat span{color:var(--muted);font-size:.78rem}
            .profile-actions{margin-top:16px;display:flex;gap:10px;flex-wrap:wrap}
            .bio-editor{margin-top:18px;border-top:1px solid #f1f2f8;padding-top:14px}
            .bio-editor summary{cursor:pointer;font-weight:700;color:var(--brand);font-size:.9rem}
            .bio-editor form{margin-top:12px}
            .thread-nav{margin-bottom:8px;font-size:.86rem}
            .thread-replies{display:flex;flex-direction:column;gap:10px}
            .thread-reply{border-left:3px solid #ddddf7;margin-left:20px;padding-left:10px}
            .login-hint{padding:16px;text-align:center;color:var(--muted)}
            .people-list{display:flex;flex-direction:column;gap:10px}
            .person{display:flex;align-items:center;gap:10px}
            .person-info{display:flex;flex-direction:column;min-width:0}
            .person-info a{font-weight:800;color:var(--ink)}
            .person-info span{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
            .tag-cloud{display:flex;gap:8px;flex-wrap:wrap}
            .tag-chip{display:inline-flex;align-items:center;gap:7px;background:#f7f7ff;
              border:1px solid #e2e2fb;border-radius:999px;padding:5px 11px;font-weight:700;
              color:var(--brand-dark);font-size:.87rem}
            .tag-chip span{background:#fff;border-radius:999px;padding:0 6px;color:var(--muted);
              font-size:.75rem}
            .tag-chip:hover{text-decoration:none;border-color:#b9b9ff}
            .notification-list{display:flex;flex-direction:column;gap:9px}
            .notification{display:flex;gap:11px;align-items:flex-start;background:#fff;
              border:1px solid var(--line);border-radius:14px;padding:13px 15px}
            .notification.unread{background:#f8f8ff;border-color:#dcdcfb}
            .notification-body p{margin:0}
            .notification-body .small{display:block;margin-top:2px}
            .error-card{text-align:center;padding:42px 24px}
            .error-code{font-size:3.4rem;font-weight:800;line-height:1;color:var(--brand);
              letter-spacing:-.05em}
            .error-card h1{margin:8px 0 6px}
            .error-card .row{justify-content:center;margin-top:18px}
            .sr-only{position:absolute;width:1px;height:1px;padding:0;margin:-1px;overflow:hidden;
              clip:rect(0,0,0,0);white-space:nowrap;border:0}
            .section-head{display:flex;align-items:baseline;justify-content:space-between;gap:12px;
              flex-wrap:wrap;margin-bottom:12px}
            .section-head h2,.explore-section>h2{margin:0;font-size:1.08rem;letter-spacing:-.02em}
            .section-link{font-size:.83rem;font-weight:700}
            .explore-section{padding:18px;margin-bottom:16px}
            .explore-section h2{margin:0 0 12px}
            .explore-reels{display:grid;grid-template-columns:repeat(auto-fill,minmax(120px,1fr));gap:10px}
            .explore-reel{position:relative;display:block;border-radius:14px;overflow:hidden;
              aspect-ratio:9/16;background:#12121f;color:#fff}
            .explore-reel video{width:100%;height:100%;object-fit:cover;display:block}
            .explore-reel-user{position:absolute;left:8px;bottom:8px;right:8px;color:#fff;
              font-size:.72rem;font-weight:700;text-shadow:0 1px 6px rgba(0,0,0,.7);
              overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
            .explore-photos{display:grid;grid-template-columns:repeat(auto-fill,minmax(112px,1fr));
              gap:7px}
            .explore-photo{display:block;aspect-ratio:1;border-radius:12px;overflow:hidden;
              background:#ececf7}
            .explore-photo img{width:100%;height:100%;object-fit:cover;display:block;
              transition:transform .2s}
            .explore-photo:hover img{transform:scale(1.04)}
            .hashtag-groups{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));
              gap:14px}
            .hashtag-group h3{margin:0 0 7px;font-size:.88rem;color:#3f4152}
            .post-video,.edit-media{position:relative;margin:12px 0 0 55px;border-radius:14px;
              overflow:hidden;background:#0f1020;max-width:560px}
            .post-video video,.edit-media video{display:block;width:100%;max-height:520px;
              background:#0f1020}
            .duration-badge{position:absolute;right:9px;bottom:9px;background:rgba(10,10,20,.78);
              color:#fff;border-radius:999px;padding:2px 8px;font-size:.72rem;font-weight:700;
              letter-spacing:.02em}
            .media-grid{display:grid;gap:5px;margin:12px 0 0 55px;max-width:560px;
              border-radius:14px;overflow:hidden}
            .media-grid.count-2{grid-template-columns:1fr 1fr}
            .media-grid.count-3{grid-template-columns:1fr 1fr 1fr}
            .media-grid.count-4{grid-template-columns:1fr 1fr}
            .media-grid img{width:100%;height:100%;object-fit:cover;display:block;
              aspect-ratio:1;background:#ececf7}
            .media-grid.count-2 img{aspect-ratio:4/3}
            .media-grid.count-4 img{aspect-ratio:1}
            .composer-media{display:flex;gap:10px;flex-wrap:wrap;margin-top:10px}
            .file-field{display:flex;flex-direction:column;gap:3px;flex:1 1 190px;
              border:1px dashed #cfd0e4;border-radius:12px;padding:9px 12px;background:#fafbff;
              font-size:.8rem;font-weight:700;color:#3f4152}
            .file-field input{font-size:.78rem;max-width:100%}
            .file-field small{color:var(--muted);font-weight:500}
            .reels{display:flex;flex-direction:column;gap:18px;max-height:78vh;overflow-y:auto;
              scroll-snap-type:y mandatory;padding:2px}
            .reel{scroll-snap-align:start;background:#fff;border:1px solid var(--line);
              border-radius:18px;overflow:hidden;box-shadow:var(--shadow);flex:0 0 auto}
            .reel-head{display:flex;align-items:center;gap:9px;padding:11px 14px}
            .reel-head a{font-weight:800;color:var(--ink)}
            .reel-video{position:relative;background:#0f1020}
            .reel-video video{display:block;width:100%;max-height:66vh;object-fit:contain;
              background:#0f1020}
            .reel-caption{padding:11px 16px 0;margin:0;overflow-wrap:anywhere}
            .reel-actions{display:flex;align-items:center;gap:8px;padding:8px 12px 13px}
            .photo-page{padding:20px}
            .photo-author{display:flex;align-items:center;gap:9px;margin-bottom:14px}
            .photo-author a{font-weight:800;color:var(--ink)}
            .photo-large{background:#0f1020;border-radius:16px;overflow:hidden;
              display:flex;align-items:center;justify-content:center;max-height:72vh}
            .photo-large img{max-width:100%;max-height:72vh;object-fit:contain;display:block}
            .photo-caption{margin:14px 0 0;overflow-wrap:anywhere}
            .photo-thumbs{display:flex;gap:7px;flex-wrap:wrap;margin:14px 0}
            .photo-thumb{display:block;width:66px;height:66px;border-radius:10px;
              overflow:hidden;border:2px solid transparent}
            .photo-thumb.active{border-color:var(--brand)}
            .photo-thumb img{width:100%;height:100%;object-fit:cover;display:block}
            .edit-media{margin-left:0;padding:10px;background:#f7f8fc}
            .edit-media .media-grid{margin:0;max-width:none}
            .edit-media .hint{display:block;margin-top:7px}
            body.auth-page{margin:0;min-height:100vh;display:flex;align-items:center;
              justify-content:center;padding:34px 16px;color:#1b1533;
              background-image:url('/static/login-bg.png'),
                linear-gradient(135deg,#c9b6ff,#8fb8ff);
              background-size:cover,cover;background-position:center,center;
              background-repeat:no-repeat,no-repeat;background-attachment:scroll,scroll;
              background-color:#8fb8ff}
            .auth-shell{width:100%;max-width:420px;display:flex;flex-direction:column;gap:14px}
            .auth-brand{font-size:1.55rem;font-weight:800;letter-spacing:-.04em;color:#2c1b5a;
              text-align:center;text-shadow:0 1px 0 rgba(255,255,255,.45)}
            .auth-brand span{color:#4f46e5}
            .auth-page .auth-card{max-width:none;width:100%;padding:34px 32px;
              background:rgba(255,255,255,.8);backdrop-filter:blur(18px);
              -webkit-backdrop-filter:blur(18px);border:1px solid rgba(255,255,255,.72);
              border-radius:24px;box-shadow:0 24px 60px rgba(76,29,149,.28);color:#1b1533}
            .auth-page .auth-card h1{margin:0 0 6px;font-size:1.62rem;letter-spacing:-.04em;
              background:linear-gradient(135deg,#5b21b6,#2563eb);
              -webkit-background-clip:text;background-clip:text;color:transparent}
            .auth-tagline{margin:0 0 4px;color:#5d5875;font-size:.92rem}
            .auth-page .stack label{color:#2f2a47}
            .auth-page .stack input{border-color:#d8d2f0;background:rgba(255,255,255,.92);
              color:#1b1533;border-radius:12px}
            .auth-page .stack input:focus{border-color:#8b5cf6;
              box-shadow:0 0 0 3px rgba(139,92,246,.16)}
            .auth-page .btn-primary{background:linear-gradient(135deg,#6d28d9,#4f46e5);
              box-shadow:0 10px 22px rgba(79,70,229,.28)}
            .auth-page .btn-primary:hover{background:linear-gradient(135deg,#5b21b6,#4338ca)}
            .auth-page .switch-link{color:#5d5875}
            .auth-page .switch-link a{font-weight:800;color:#4f46e5}
            .auth-page .alert{margin-bottom:14px}
            .auth-page .demo-note{background:rgba(247,247,255,.9);border-color:#ddd6fe;
              color:#4b4d63}
            .auth-page .demo-note code{background:#fff;border-color:#ddd6fe}
            @media(max-width:860px){
              .layout{grid-template-columns:1fr;gap:18px;margin-top:18px}
              .sidebar{position:static;order:2}
              .nav-search{order:3;flex-basis:100%;max-width:none}
              .nav-links{margin-left:0;flex:1;justify-content:flex-end}
              .post-content,.post-actions,.post-video,.media-grid{margin-left:0}
              .reels{max-height:none}
            }
            @media(max-width:520px){
              .nav-inner{padding:9px 13px;gap:9px}
              .nav-links{gap:2px}
              .nav-link{padding:7px 7px;font-size:.85rem}
              .layout{padding:0 12px}
              .post{padding:14px}
              .profile-head{padding:18px}
              .profile-top{gap:13px}
              .thread-reply{margin-left:6px}
              .explore-section{padding:14px}
              .explore-reels{grid-template-columns:repeat(auto-fill,minmax(104px,1fr))}
              body.auth-page{align-items:flex-start;padding:18px 12px;
                background-attachment:scroll,scroll}
              .auth-page .auth-card{padding:24px 20px;border-radius:20px}
              .auth-page .auth-card h1{font-size:1.42rem}
              .reel-video video{max-height:56vh}
            }
            """;
}
