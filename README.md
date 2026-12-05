# Chatter Stream

**A lightweight microblogging platform built with nothing but Java 17 and the JDK.**

Chatter Stream is a complete Project-Based Learning (PBL) submission: a working
microblogging web application, a dependency-free test suite, a multi-stage
Docker image, and full project documentation. There is no Maven, no Gradle, no
external JAR, no JavaScript, and no build step beyond `javac`.

```
Java 17+  •  com.sun.net.httpserver  •  java.nio.file  •  javax.crypto  •  HTML/CSS in Java
```

---

## Highlights

- **Accounts** — register, login, logout, PBKDF2WithHmacSHA256 + random salt,
  constant-time password comparison, HttpOnly `SameSite=Lax` session cookies.
- **Chats** — create (280 characters), edit your own (shows *edited*), delete
  your own, reply in threads, like/unlike, repost with a "Reposted by" banner.
- **Media posts** — attach one MP4 video and/or up to four JPEG, PNG or WebP
  photos to an ordinary chat. Video-only and image-only posts are allowed.
- **Reels** — a scroll-snap vertical player at `/reels`, five videos per page,
  with duration badges and full HTTP byte-range streaming.
- **Explore** — a six-section discovery page with trending tags, reels, photo
  highlights, curated hashtag groups, people to follow and the latest chats.
- **Feeds** — global and following feeds, newest first, 10 per page with
  Previous/Next pagination; profiles also have a video-only tab.
- **Social** — profiles, editable bio, follower/following/post counts,
  follow/unfollow, hashtags, mentions, trending sidebar, who-to-follow.
- **Search & notifications** — users, chats and hashtags; liked, replied,
  mentioned and followed notifications with an unread navbar badge and
  "mark all as read".
- **Auth pages** — centred frosted card over a bundled lilac/blue background,
  with a graceful gradient fallback if the image is missing.
- **Security** — escape-then-linkify rendering, per-session CSRF tokens on every
  POST, multipart upload validation, server-side size/duration checks,
  relative-only redirects, post and upload rate limiting, and security headers.
- **Persistence** — thread-safe in-memory repositories saved to escaped TSV
  after every change with atomic temp-file replacement and load on startup.
- **Zero-dependency tests** - 76 tests, 76 passing, including real HTTP tests for
  CSRF, sessions, XSS, multipart uploads, byte ranges and static assets.

---

## Quick start

### Prerequisites

- JDK 17 or newer (`java -version`, `javac -version`)
- No other dependencies

### Option 1: compile and run directly

Unix / macOS / Git Bash:

```bash
cd chatter-stream
javac -d out $(find src -name "*.java")
java -cp out com.chatterstream.Main
```

Windows PowerShell:

```powershell
cd chatter-stream
$sources = Get-ChildItem -Recurse src -Filter *.java | ForEach-Object { $_.FullName }
javac -d out $sources
java -cp out com.chatterstream.Main
```

Custom port:

```bash
java -cp out com.chatterstream.Main 9090
# or
PORT=9090 java -cp out com.chatterstream.Main
```

Open **http://localhost:8080**.

### Option 2: run scripts (compile → test → run)

```bash
./run.sh          # Linux/macOS/Git Bash
run.bat           # Windows
```

Both scripts compile the application, compile and run all tests, stop if a test
fails, and only then start the server.

### Option 3: Docker

```bash
docker build -t chatter-stream .
docker run --rm -p 8080:8080 -v chatter-data:/app/data chatter-stream
```

The Docker build compiles the app with JDK 17, runs the complete test suite, and
ships only the compiled classes on a JRE 17 Alpine runtime.

---

## Demo accounts

| Username | Password   | Persona                                  |
|----------|------------|------------------------------------------|
| `demo`   | `demo123`  | Main demo account                        |
| `alice`  | `alice123` | Weekend hiker, coffee and bakeries       |
| `bob`    | `bob123`   | Music collector and amateur cook         |
| others   | `password123` | 19 more fictional community members   |

On first run the versioned seeder (`DemoDataSeeder.SEED_VERSION = 2`) creates
22 fictional people, a realistic follow graph, about 97 top-level chats
(including 8 video posts and 5 photo posts), 36 replies, 18 reposts, likes,
notifications and timestamps spread over the previous seven days. All bios are
non-programming and the content is safe for a classroom demo. The old
Java-themed seed is replaced automatically. The marker is `data/seed.version`;
delete it (or the whole `data/` directory) to reseed.

Seed media is optional and never fetched at runtime. `assets/login-bg.png` is
served for the auth pages, and `seed-media/` supplies eight short MP4 clips plus
ten generated photos. If those files are absent the app still starts, seeds text
only, and prints a short instruction. See `seed-media/SOURCES.md`.

---

## Project structure

```text
chatter-stream/
├── src/com/chatterstream/
│   ├── Main.java
│   ├── model/        User.java, Post.java, Notification.java
│   ├── repository/   UserRepository.java, PostRepository.java,
│   │                 NotificationRepository.java
│   ├── media/       Mp4Validator.java, ImageValidator.java,
│   │                 ByteRange.java, MediaStore.java
│   ├── service/      AuthService.java, PostService.java, FeedService.java,
│   │                 NotificationService.java, SearchService.java,
│   │                 TrendingService.java, AppServices.java,
│   │                 DemoDataSeeder.java, RateLimiter.java
│   ├── web/          Router.java, HomeHandler.java, AuthHandler.java,
│   │                 PostHandler.java, ProfileHandler.java, SearchHandler.java,
│   │                 TagHandler.java, NotificationHandler.java, HealthHandler.java,
│   │                 DiscoverHandler.java, PhotoHandler.java, MediaHandler.java,
│   │                 MultipartParser.java, StaticAssets.java,
│   │                 HtmlRenderer.java, SessionManager.java, CsrfProtection.java,
│   │                 FormParser.java, RequestContext.java, Handler.java
│   ├── util/         PasswordHasher.java, HtmlEscaper.java, TimeFormatter.java,
│   │                 Validator.java, HashtagParser.java, FileStore.java, Tsv.java
│   └── exception/    ValidationException.java, AuthException.java
├── test/com/chatterstream/
│   ├── TestRunner.java, TestEnv.java, ChatterStreamTests.java
│   ├── SecurityTests.java, ServiceTests.java
│   ├── PersistenceTests.java, WebTests.java, MediaTests.java
├── assets/           login-bg.png (source asset, never ignored)
├── seed-media/       optional demo clips, images/ and SOURCES.md
├── docs/             problem statement, requirements, design, test report,
│                     user manual, project report, slides, viva, README
├── data/             runtime TSV files and uploaded media (created automatically)
├── run.sh, run.bat
├── Dockerfile
├── .gitignore
├── LICENSE
└── README.md
```

---

## Routes

| Method | Path | Purpose |
|--------|------|---------|
| GET | `/` | Global feed (`?page=N`) |
| GET | `/following` | Feed of followed accounts |
| GET | `/explore` | Six-section discovery page |
| GET | `/reels` | Scroll-snap video feed (`?page=N`, 5 per page) |
| GET | `/health` | Plain-text `OK` health probe |
| GET/POST | `/register` | Registration form / create account |
| GET/POST | `/login` | Login form / authenticate |
| POST | `/logout` | End session (CSRF protected) |
| POST | `/post` | Create chat or reply (multipart with optional video/photos) |
| GET | `/post/{id}` | Thread view |
| GET | `/post/{id}/edit` | Edit form |
| POST | `/post/{id}/edit` | Save edit |
| POST | `/post/{id}/delete` | Delete own chat |
| POST | `/post/{id}/like` | Toggle like |
| POST | `/post/{id}/repost` | Repost another user's chat |
| GET | `/u/{username}` | Profile (`?filter=videos` for the video tab) |
| GET | `/u/{username}/videos` | Profile video-only tab |
| GET | `/media/{id}` | Stream a stored MP4 (HTTP ranges) |
| GET | `/img/{id}` | Serve a stored photo with its real MIME type |
| GET | `/photo/{id}` | Photo detail page with post context |
| GET | `/static/login-bg.png` | Whitelisted auth background |
| POST | `/u/{username}/follow` | Toggle follow |
| POST | `/u/{username}/bio` | Update own bio |
| GET | `/tag/{tag}` | Hashtag feed |
| GET | `/search?q=...` | Search users/chats/tags |
| GET | `/notifications` | Notification centre |
| POST | `/notifications/read` | Mark all read |

---

## Screenshots

Screenshots are stored under `docs/screenshots/` (placeholder paths until final
capture; the application UI is fully implemented and responsive):

- `docs/screenshots/home-feed.png` — global feed, composer, sidebar
- `docs/screenshots/thread.png` — conversation and replies
- `docs/screenshots/profile.png` — profile, stats and bio editor
- `docs/screenshots/reels.png` — scroll-snap video player
- `docs/screenshots/explore.png` — discovery sections and photo grid
- `docs/screenshots/login.png` — frosted auth card on the bundled background
- `docs/screenshots/notifications.png` — unread notification list
- `docs/screenshots/search.png` — people/chats/hashtags results
- `docs/screenshots/mobile.png` — responsive mobile layout

---

## Documentation

| Document | Contents |
|----------|----------|
| [docs/problem-statement.md](docs/problem-statement.md) | Background, problem, objectives, scope, users |
| [docs/requirements.md](docs/requirements.md) | Functional/non-functional requirements, constraints |
| [docs/design.md](docs/design.md) | Architecture, ER, class, sequence and use-case diagrams |
| [docs/test-report.md](docs/test-report.md) | All 76 test cases with real results and live HTTP checks |
| [docs/user-manual.md](docs/user-manual.md) | Step-by-step guide for every feature |
| [docs/project-report.md](docs/project-report.md) | Full PBL report with literature and security analysis |
| [docs/presentation-outline.md](docs/presentation-outline.md) | 12-slide outline and 2-minute demo script |
| [docs/viva-questions.md](docs/viva-questions.md) | 27 viva questions with concise answers |
| [docs/README.md](docs/README.md) | Documentation index and project overview |

---

## Technical notes

### Persistence format

Each repository writes a documented, escaped tab-separated file:

```text
users.tsv          id  username  passwordHash  salt  bio  createdAt  followingIds  followerIds
posts.tsv          id  authorId  content  createdAt  editedAt  parentId  repostOfId  likedByIds
                   videoId  videoDurationMs  videoSizeBytes  imageIds
notifications.tsv  id  recipientId  actorId  type  postId  createdAt  read
seed.version       numeric demo-seed version marker
```

`posts.tsv` still reads the original 8-column format; new rows use the
12-column media-aware version. Uploaded videos live in `data/media/` and photos
in `data/media/images/`, both with random UUID names generated by the server.

Every write goes to a sibling temp file and is moved over the target. Where the
file system supports `ATOMIC_MOVE` that is used; cloud-synced folders on Windows
can reject atomic replacement of an existing file, so a same-directory rename
fallback guarantees a complete file either way.

### Tests

```bash
# after compiling src and test as shown above
java -cp "out;test-out" com.chatterstream.ChatterStreamTests   # Windows
java -cp "out:test-out" com.chatterstream.ChatterStreamTests   # Unix
```

The custom runner prints one numbered PASS/FAIL line per case and exits non-zero
on failure. The suite creates its own temp data directories and ephemeral HTTP
ports, so it never touches the real `data/` directory. See
[docs/test-report.md](docs/test-report.md) for all 76 cases.

### Why no frameworks?

The constraint is the curriculum: implement HTTP routing, sessions, CSRF,
password hashing, persistence and a templating layer with only the JDK. The
result is small, transparent and easy to audit. See
[docs/design.md](docs/design.md) for the trade-off discussion.

### Rate limits

`PostService` allows **20 posts per user per 10 minutes** using a sliding window
in `RateLimiter`. Video uploads have their own **5 per user per 10 minutes**
limiter. Reposts count as posts. Limit failures return a friendly flash message
instead of a stack trace.

### Media pipeline

- Uploads use a streaming multipart parser; file parts go straight to temporary
  files and are never buffered in memory.
- Videos must start with an ISO base media `ftyp` box and expose a readable
  `moov/mvhd` duration. The parser handles 64-bit box sizes, boxes that extend
  to end-of-file, and a `moov` box placed after the media data.
- Limits: **50 MB** and **under 180 seconds** per video; **8 MB** each and at
  most **4** photos. Accepted images are JPEG, PNG and WebP by signature, not by
  file name.
- Stored names are server-generated UUIDs. Requests re-validate the id against a
  strict pattern, so traversal and unsafe extensions are impossible.
- `GET /media/{id}` implements `Accept-Ranges: bytes`, `206 Partial Content`,
  `Content-Range`, exact `Content-Length`, `416` for bad ranges, and
  `video/mp4`. Photos are served with their sniffed MIME type.
- Deleting a post deletes its video and photos. Editing can change text but
  cannot swap or remove the attached media.

### Security summary

- PBKDF2WithHmacSHA256, 60,000 iterations, 16-byte random salt, 256-bit key.
- `MessageDigest.isEqual` for hash and CSRF comparisons.
- CSRF token per session, hidden `_csrf` field on every POST, HTTP 403 on failure.
- HTML escape first, linkify second; only `[A-Za-z0-9_]` may enter generated links.
- CSP `default-src 'none'`, `media-src 'self'`, `img-src 'self' data:`,
  `X-Frame-Options: DENY`, `nosniff`, `no-store` on HTML.
- Relative-only redirect validation prevents open redirects.
- Static files only come from an exact whitelist; uploaded names never reach the
  file system.
- Passwords and session tokens are never logged.

---

## Limitations

- Single-process, in-memory data model; no horizontal scaling or live sync
  between instances.
- TSV snapshots rewrite the whole file on change; fine for a classroom/demo
  community, not for millions of posts.
- Media is stored on the local disk only; there is no transcoding, thumbnail
  generation, CDN or virus scanning. Videos must already be browser-friendly
  H.264/AAC MP4 files.
- No email verification, password reset, direct messages, blocking, or
  moderation tools.
- Sessions are in memory, so a restart logs everyone out (data survives).
- No HTTPS termination in the app itself; deploy behind a TLS proxy and add the
  `Secure` cookie attribute for production.
- Follow, like and notification counts are computed from in-memory collections
  and are not paginated separately.

## Future work

- SQLite/PostgreSQL repository implementations behind the existing interfaces.
- WebSocket or Server-Sent Events live feed.
- Server-side video transcoding, thumbnails, polls, bookmarks and direct
  messages.
- Password reset, email verification, 2FA and account deletion.
- Moderation, reporting, blocking and rate limits per IP as well as per user.
- Full accessibility audit, localisation, and automated screenshot tests.
- Load testing and a multi-instance deployment with shared storage.

---

## License

MIT — see [LICENSE](LICENSE). Copyright (c) 2026 Chatter Stream contributors.
