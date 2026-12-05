# User Manual

## 1. What is Chatter Stream?

Chatter Stream is a small microblogging website: you publish short "chats" of up
to 280 characters, reply to other people, like and repost, follow accounts, and
read notifications. The entire interface is plain HTML and CSS — no JavaScript is
required.

---

## 2. Quick start

### 2.1 Requirements

- Java 17 or newer installed.
- Port 8080 available (or choose another port).

Check Java:

```bash
java -version
javac -version
```

### 2.2 Start the server

From the `chatter-stream` directory:

**Unix / macOS / Git Bash**

```bash
./run.sh
```

**Windows**

```bat
run.bat
```

**Manual compile and run**

```bash
javac -d out $(find src -name "*.java")
java -cp out com.chatterstream.Main
```

Custom port:

```bash
java -cp out com.chatterstream.Main 9090
# or
PORT=9090 java -cp out com.chatterstream.Main
```

The banner shows the exact URL:

```text
=====================================================
 Chatter Stream is running!
 Open in browser:  http://localhost:8080
 Network URL:      http://192.168.1.20:8080
 Demo login:       demo / demo123
=====================================================
```

Open the **Open in browser** URL. The server binds to `0.0.0.0`, so another
device on the same network can use the **Network URL**.

### 2.3 First-run demo data

The first start creates a versioned demo community (marker
`data/seed.version`). If an older seed is detected, it is replaced automatically:

| Username | Password   | Profile |
|----------|------------|---------|
| `demo`   | `demo123`  | Main demo account |
| `alice`  | `alice123` | Weekend hiker, coffee and bakeries |
| `bob`    | `bob123`   | Music collector and amateur cook |
| others   | `password123` | 19 more fictional community members |

There are 22 people, about 151 chats including replies and reposts, likes,
follows, hashtags, mentions and notifications spread over seven days. Eight
chats have a short MP4 and five have photo sets. The bundled media comes from
`seed-media/`; if it is missing, the community still seeds as text and prints a
notice. To reset the demo, stop the server and delete `data/seed.version`,
`data/*.tsv` and `data/media/`, then start again.

---

## 3. Create an account

1. Click **Sign up** in the navbar.
2. Enter a username:
   - 3–20 characters;
   - letters, digits and underscore only (`A-Z`, `a-z`, `0-9`, `_`).
3. Enter a password of at least 6 characters.
4. Repeat it in **Confirm password**.
5. Click **Create account**.

You are logged in immediately and sent to the home feed with a welcome message.
Errors (duplicate username, short password, mismatch, invalid characters) are
shown above the form and the username is preserved.

## 4. Log in and log out

### Log in

1. Click **Log in**.
2. Enter a username and password.
3. Click **Log in**.

A wrong username or password shows the same generic message, so the site does not
reveal which usernames exist. The login page also shows the demo credentials.

### Log out

Click **Log out** in the navbar. This sends a CSRF-protected POST, destroys the
session and returns you to the login page.

---

## 5. The home feed

After logging in, `/` shows:

- **Composer** — a text box with a "Max 280 characters" hint.
- **Global / Following tabs** — switch feeds.
- **Chat cards** — avatar, `@username`, relative time (`5m`, `3h`, `2d`), content,
  and action buttons.
- **Right sidebar** — Trending now (top 5 hashtags from the last 24 hours) and
  Who to follow (3 accounts you do not follow).

### Create a chat

1. Type into **What's happening?** on the home page.
2. Keep it at or below 280 characters. The box uses the browser's `maxlength` and
   the server independently rejects longer content.
3. Click **Post chat**.

Your chat appears at the top of the feed. If you mention `@username` (3–20
characters), a notification is sent to that user if the account exists. Hashtags
become clickable links.

### Attach photos or a video

The composer also has optional file pickers:

- **Photos** — up to four JPEG, PNG or WebP files, each 8 MB or smaller. The
  server checks the file signature, not the extension, stores each image under
  a random name and shows a responsive grid in the feed.
- **Video** — one MP4 file, 50 MB or smaller and under three minutes. The server
  checks the ISO `ftyp` signature and reads the duration from `moov/mvhd`, so a
  file renamed to `.mp4` is still rejected. A duration badge appears on the
  player.
- Text is optional when media is attached. A post can be video-only or
  image-only. Photos and a video can be combined with text.
- Video uploads are limited to **5 per user per 10 minutes**; ordinary posting
  remains at 20 per 10 minutes.
- After posting, the author can edit the text but cannot swap or remove the
  attached media. Deleting the post deletes its files.

### Edit a chat

1. Find your own chat; click **Edit** under it.
2. Change the text and click **Save changes**.
3. The card now shows an **edited** label. The original creation time stays; the
   tooltip shows the full timestamp.

Only the author sees **Edit**. Trying to open another user's edit URL directly
returns a friendly 403 page.

### Delete a chat

Click **Delete** under your own chat. A confirmation page is not used (there is
no JavaScript), so the action is immediate. Deleting a chat also deletes its
replies and any reposts of it; a flash message reports how many items were
removed. You can only delete your own content.

### Reply in a thread

1. Click the **speech-bubble** action on a chat, or click its timestamp/content
   link, to open `/post/{id}`.
2. The conversation root is shown, then a reply box, then all replies in
   chronological order.
3. Write a reply and click **Post reply**. Replies show "Replying to @author".
4. Opening a reply's URL shows the whole conversation, not an isolated message.

### Like and unlike

Click the **heart** action. The count and the filled state update. Clicking again
removes your like. Liking someone else's chat creates a notification for its
author; you cannot generate a notification for yourself.

### Repost

On another user's chat, click the **repost arrows**. A new wrapper appears in
feeds with a green **Reposted by @you** banner and the original author/content.
Likes and replies stay on the original. Clicking repost twice shows "You already
reposted this chat." To remove it, open your profile and click **Undo repost** on
the wrapper. You cannot repost your own chat.

### Pagination

Feeds show 10 chats per page. Use **Previous** / **Next** at the bottom. The
address uses `?page=N`. Invalid or huge page numbers are clamped to the first or
last page instead of showing an error.

### Following feed

Click **Following** in the navbar to see chats from accounts you follow plus your
own chats. If you follow nobody, the page suggests following people from the
sidebar.

### Explore

Open **Explore** in the navbar to see six discovery sections: trending tags,
recent reels, photo highlights, curated hashtag groups, people to follow and the
latest chats. Every photo links to a detail page with the original chat, and
every reel links back to its conversation.

### Reels

**Reels** plays short videos in a vertical scroll-snap feed, five per page.
Each card has native HTML5 controls (`controls`, `preload="metadata"`,
`playsinline`), a duration badge and a link to the full chat. Use **Next** and
**Previous** at the bottom for more pages. Videos stream with HTTP byte ranges,
so seeking works without downloading the whole file.

---

## 6. Profiles

Open a profile by clicking any avatar, `@username`, or mention.

A profile shows:

- large avatar with the first letter of the username and a deterministic colour;
- username and bio;
- **chats**, **followers** and **following** counts;
- the user's chats with pagination;
- a **Chats / Videos** tab. **Videos** shows only posts with a video, so reels
  can be browsed per person.

### Follow / unfollow

- Logged in, viewing someone else: click **Follow**. The button changes to
  **Unfollow** and the follower count increases.
- The target receives a FOLLOW notification.
- You cannot follow yourself.

### Edit your bio (owner only)

1. Open your own profile (`@yourname` in the navbar).
2. Expand **Edit bio**.
3. Enter up to 160 characters and click **Save bio**.
4. The bio supports hashtags and mentions as links and is escaped for safety.

---

## 7. Hashtags

- Write `#java` in a chat. It becomes a link to `/tag/java`.
- Tags are case-insensitive: `#Java` and `#java` share the same tag page.
- A tag page lists all matching chats, newest first, with pagination.
- The **Trending now** sidebar shows the five most-used tags in the last 24
  hours, with chat counts.

## 8. Mentions

- Write `@alice`. It becomes a profile link.
- If `alice` exists, she receives a MENTION notification linked to the chat.
- Mentions of unknown usernames remain plain text links that lead to a friendly
  404 if opened.
- An e-mail address such as `name@example.com` is not treated as a mention
  because the `@` is preceded by a letter.
- Mentioning the author of the post you are replying to does not create a
  duplicate notification (they already get a REPLY notification).

## 9. Search

Use the search box in the navbar or go to `/search`.

- Query matches usernames and bios (people section).
- Query matches chat text (chats section).
- Query matches hashtags; `#java` and `java` both find the tag.
- Blank queries show a prompt; no results shows a friendly empty state.
- Results are capped (10 people, 20 chats, 20 tags) to keep the page fast.

Examples:

- `demo` — finds the demo profile and chats mentioning demo.
- `#java` — finds the java hashtag and chats containing `#java`.
- `security` — finds carol's bio, chats and the `#security` tag.

## 10. Notifications

Click **Notifications** in the navbar. A badge shows unread count (99+ beyond
99).

Notification types:

| Type | Meaning | Link |
|------|---------|------|
| LIKE | Someone liked your chat | The liked chat |
| REPLY | Someone replied to your chat | The reply |
| MENTION | Someone mentioned you | The chat containing the mention |
| FOLLOW | Someone followed you | The follower's profile |

- Unread items have a tinted background.
- Click **Mark all as read** to clear the badge.
- Self-actions never produce notifications.
- Only your own notifications are visible.

## 11. Health endpoint

For monitoring or Docker probes:

```bash
curl http://localhost:8080/health
# OK
```

It returns HTTP 200, `text/plain`, body exactly `OK`, and does not create a
session.

## 12. Mobile and accessibility

- The layout collapses to one column below 860 px; the sidebar moves below the
  feed and the search box uses the full width.
- Tap targets are at least ~34 px, forms have labels, buttons have descriptions,
  and `:focus-visible` outlines support keyboard navigation.
- No JavaScript, no external fonts, no third-party requests; the CSP blocks
  outside resources.

## 13. Errors and flashes

| Message / page | Meaning | What to do |
|----------------|---------|------------|
| "Security check failed" (403) | CSRF token missing/expired | Refresh the page and submit again |
| "You are posting too fast" | 20 posts/reposts in 10 minutes | Wait a few minutes |
| "That username is already taken" | Duplicate account | Choose another username |
| "Password must be at least 6 characters" | Too short | Use 6+ characters |
| "A chat cannot be longer than 280 characters" | Server-side limit | Shorten the text |
| "You can only change your own chats" | Direct URL attempt on someone else's content | Use your own post |
| "Page not found" (404) | Bad URL, deleted post/user | Use Home or Search |
| "Please log in" redirect | Session expired or no login | Log in again |

Successes (chat posted, bio updated, follow/unfollow, mark-read) appear as green
flash messages once, then disappear on the next navigation.

## 14. Troubleshooting

### Port 8080 is in use

Use another port:

```bash
java -cp out com.chatterstream.Main 9090
```

or stop the other process. On Windows:

```powershell
Get-NetTCPConnection -LocalPort 8080 -State Listen
```

### Browser did not open

Headless/server environments cannot open a browser. Copy the URL from the banner
manually. Set `CHATTER_NO_BROWSER=true` to suppress the attempt.

### Data does not persist

The server writes to `data/` relative to the working directory, or to
`CHATTER_DATA_DIR` if set. Ensure that directory is writable. Look for
`users.tsv`, `posts.tsv`, `notifications.tsv`, the marker `seed.version` and the
media folders `media/` and `media/images/`.

### Uploads are rejected

- Photos must be JPEG, PNG or WebP and 8 MB or smaller; at most four per post.
- A video must be a real MP4 with an `ftyp` box, 50 MB or smaller and under
  three minutes.
- Five video uploads per user per 10 minutes are allowed. Wait for the window
  to pass or restart with an empty data directory for a clean demo.
- The bundled `seed-media/` files are optional. If they are absent the app still
  starts and prints a notice; copy clips or images into that folder and delete
  `data/seed.version` to import them on the next start.

### Reset the demo

Stop the server, delete `data/*.tsv`, `data/seed.version` and `data/media/`,
then start again. All accounts, chats, photos and videos return to the seeded
state.

### Sessions were lost after restart

Sessions are intentionally in memory. Restarting the server logs everyone out;
persisted posts, users, likes, follows and notifications remain.

### Docker

```bash
docker build -t chatter-stream .
docker run --rm -p 8080:8080 -v chatter-data:/app/data chatter-stream
```

Then open `http://localhost:8080`. The named volume keeps data between
containers.
