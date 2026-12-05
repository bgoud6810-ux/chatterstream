# Requirements Specification

## 1. Functional requirements

Priority: **M** = must have, **S** = should have, **C** = could have. All
must-have and should-have requirements are implemented.

### 1.1 Accounts and sessions

| ID | Priority | Requirement | Acceptance criteria |
|----|----------|-------------|---------------------|
| FR-01 | M | Register an account | Username 3–20 chars `[A-Za-z0-9_]`, password ≥ 6 chars, confirmation must match |
| FR-02 | M | Reject duplicate usernames | Duplicate check is case-insensitive and returns a friendly 400 page |
| FR-03 | M | Log in | Correct credentials create a session; incorrect credentials show one generic error |
| FR-04 | M | Log out | POST `/logout` with CSRF destroys the session and expires the cookie |
| FR-05 | M | Session cookie | Random 256-bit token, `HttpOnly`, `SameSite=Lax`, `Path=/`, 7-day expiry |
| FR-06 | M | Session fixation protection | Login issues a fresh session token and invalidates the anonymous one |
| FR-07 | S | Auth-aware navigation | Navbar shows Login/Register or Home/Following/Notifications/Profile/Logout |

### 1.2 Posts, replies and reactions

| ID | Priority | Requirement | Acceptance criteria |
|----|----------|-------------|---------------------|
| FR-08 | M | Create a chat | Non-blank, trimmed, ≤ 280 characters; author attached; timestamp assigned |
| FR-09 | M | Character limit | 280 accepted, 281 rejected server-side |
| FR-10 | M | Edit own chat | Only author may edit; content re-validated; `edited` marker shown |
| FR-11 | M | Delete own chat | Only author may delete; replies and reposts are cascaded |
| FR-12 | M | Reply | Reply stores `parentId`; thread view shows root plus chronological replies |
| FR-13 | M | Like/unlike | Toggle updates count and viewer state; liking notifies the author |
| FR-14 | M | Repost | Repost another user's post; duplicate and self-reposts rejected; "Reposted by" shown |
| FR-15 | M | Rate limit | Maximum 20 posts/reposts per user per 10 minutes with friendly message |
| FR-16 | S | Edited marker | Edited chats display an "edited" label and full timestamp tooltip |

### 1.3 Feeds and discovery

| ID | Priority | Requirement | Acceptance criteria |
|----|----------|-------------|---------------------|
| FR-17 | M | Global feed | All posts, newest first, 10 per page |
| FR-18 | M | Following feed | Posts by self and followed users, newest first, 10 per page |
| FR-19 | M | Pagination | `?page=N` with Previous/Next; out-of-range pages clamp safely |
| FR-20 | M | Hashtags | `#tag` links to `/tag/{tag}`; tag page lists matching chats |
| FR-21 | M | Mentions | `@username` links to profile and creates a notification for existing users |
| FR-22 | M | Trending | Top 5 hashtags by occurrences in the last 24 hours |
| FR-23 | M | Who to follow | Up to 3 accounts the viewer does not follow |
| FR-24 | M | Search | `/search?q=` searches usernames, bios, post bodies and hashtags |
| FR-25 | S | Empty states | Friendly message when feed, tag, search or notification list is empty |

### 1.4 Profiles and social graph

| ID | Priority | Requirement | Acceptance criteria |
|----|----------|-------------|---------------------|
| FR-26 | M | Profile page | `/u/{username}` shows avatar, bio, post/follower/following counts and posts |
| FR-27 | M | Edit bio | Owner only, ≤ 160 characters, persisted |
| FR-28 | M | Follow/unfollow | Toggle updates both user sets and notifies the target |
| FR-29 | M | Profile posts | Paginated list of chats authored by the profile owner |
| FR-30 | S | Follow state | Profile button reads "Follow" or "Unfollow" correctly |

### 1.5 Notifications

| ID | Priority | Requirement | Acceptance criteria |
|----|----------|-------------|---------------------|
| FR-31 | M | Notification creation | Created for likes, replies, mentions and follows; self-actions suppressed |
| FR-32 | M | Notification list | `/notifications` lists newest first with actor, type and time |
| FR-33 | M | Unread badge | Navbar shows unread count, capped display at 99+ |
| FR-34 | M | Mark all read | POST endpoint clears unread state for the recipient only |
| FR-35 | S | Notification links | Related post and actor link to the thread/profile |

### 1.6 Platform behaviour

| ID | Priority | Requirement | Acceptance criteria |
|----|----------|-------------|---------------------|
| FR-36 | M | Health check | `GET /health` returns HTTP 200 and exactly `OK` |
| FR-37 | M | Friendly errors | 404/403/400/500 pages with no stack trace |
| FR-38 | M | Flash messages | Success/error notices survive redirects and are shown once |
| FR-39 | M | Demo seed | Versioned first-run seed creates 22 fictional users, ~97 top-level chats (including video/photo posts), 36 replies, 18 reposts, likes, follows and notifications over 7 days |
| FR-40 | M | Persistence | Save after every change and reload all state on startup |
| FR-41 | S | Port override | First argument overrides `PORT`; default 8080; bind `0.0.0.0` |
| FR-42 | C | Browser launch | Try `java.awt.Desktop.browse`, ignore headless failures |
| FR-43 | M | Video upload | One optional MP4 per post; `ftyp` signature; duration from `moov/mvhd` (including moov at EOF); under 180 s; 50 MB max |
| FR-44 | M | Video streaming | `/media/{id}` supports `Accept-Ranges`, `206`, `Content-Range`, exact `Content-Length`, `416` and `video/mp4` |
| FR-45 | M | Photo upload | 1-4 JPEG/PNG/WebP images by signature; 8 MB each; random server names; `/img/{id}` and `/photo/{id}` |
| FR-46 | M | Reels | `/reels` scroll-snap feed, five videos per page, navbar link and duration badges |
| FR-47 | M | Explore | `/explore` with trending, reels, photo highlights, hashtag groups, people and latest chats |
| FR-48 | M | Profile videos | `/u/{name}/videos` and `?filter=videos` show only video posts |
| FR-49 | M | Seed media | Optional `seed-media/` clips and `seed-media/images/` are validated, copied into managed storage and attached; missing media falls back to text with a notice |
| FR-50 | M | Auth background | `/static/login-bg.png` from a fixed whitelist with correct headers; missing file falls back to the CSS gradient |
| FR-51 | M | Media lifecycle | Deleting a post deletes its files; editing text cannot swap or remove media; uploads limited to 5 per user per 10 minutes |

## 2. Non-functional requirements

| ID | Category | Requirement | Verification |
|----|----------|-------------|--------------|
| NFR-01 | Security | Passwords stored as PBKDF2WithHmacSHA256 hash + 16-byte salt, 60,000 iterations | Hash tests; data file inspection |
| NFR-02 | Security | All password/hash comparisons use constant-time equality | Code review; `MessageDigest.isEqual` in `PasswordHasher` and `CsrfProtection` |
| NFR-03 | Security | All user text escaped before rendering; linkify only escaped text | XSS unit and HTTP tests |
| NFR-04 | Security | CSRF token required on every POST; missing/invalid returns 403 | Integration test and live curl check |
| NFR-05 | Security | Redirect targets limited to single-slash relative paths | Unit test and live 303 Location check |
| NFR-06 | Security | Passwords and session tokens never logged | Code review; only non-sensitive error strings logged |
| NFR-07 | Reliability | Atomic persistence: temp file + replace, no partial files | Atomic-write tests; fallback for locked Windows folders |
| NFR-08 | Reliability | Thread-safe repositories for concurrent HTTP workers | `synchronized` repositories; concurrent sets; fixed thread pool |
| NFR-09 | Performance | Typical page renders under 100 ms on demo data | Observed locally; in-memory indexing and small data |
| NFR-10 | Usability | Responsive layout from 360 px to desktop; no JavaScript required | CSS media queries; HTML forms only |
| NFR-11 | Accessibility | Semantic landmarks, labels, focus styles, `aria-label` on icon actions | Rendered markup review |
| NFR-12 | Maintainability | Layered packages, Javadoc, no dependency graph beyond JDK | `-Xlint:all` clean compile |
| NFR-13 | Testability | Tests run without external services or libraries, isolated temp data | 76 tests; exit code 0 |
| NFR-17 | Media safety | Uploads are streamed to disk, sniffed, capped and renamed; ids re-validated on every read | Unit, HTTP and traversal tests |
| NFR-14 | Portability | Java 17 compatibility; Windows/Linux scripts; Docker | `--release 17` compile; scripts; Dockerfile |
| NFR-15 | Deployability | Multi-stage Docker image on JRE 17, health endpoint, data volume | Dockerfile |
| NFR-16 | Privacy | Only public profiles, no tracking, no third-party requests, data stays local | CSP blocks external resources; no analytics |

## 3. Constraints

| ID | Constraint |
|----|------------|
| C-01 | Java 17 or newer only; no frameworks and no third-party libraries |
| C-02 | No Maven/Gradle; build with `javac` and run with `java` |
| C-03 | No JavaScript files and no client-side scripting; HTML forms and links only |
| C-04 | Web UI generated from Java (text blocks / string builders) |
| C-05 | HTTP via `com.sun.net.httpserver.HttpServer`, bind `0.0.0.0` |
| C-06 | Persistence via `java.nio.file`; password hashing via `javax.crypto` |
| C-07 | Custom test runner; no JUnit |
| C-08 | Data directory auto-created; versioned seed runs when the marker is missing/outdated or no users exist |
| C-09 | Single server process; no external database or cache |

## 4. Assumptions

| ID | Assumption |
|----|------------|
| A-01 | The evaluator has a JDK 17+ installed and can run terminal commands |
| A-02 | The application runs on localhost over HTTP for the demo; TLS is terminated by a proxy in production |
| A-03 | The community size and data volume fit comfortably in memory |
| A-04 | UTC/system local clock is reasonably accurate; relative times are display-only |
| A-05 | Usernames are unique and case-insensitive; no display-name layer is required |
| A-06 | A 280-character limit counts Java `String` characters (UTF-16 code units) |
| A-07 | Browsers support modern HTML5 form validation and CSS |
| A-08 | File system allows creating a `data` directory beside the application |

## 5. Traceability summary

| Requirement group | Primary implementation | Primary tests |
|-------------------|------------------------|---------------|
| Accounts (FR-01-07) | `AuthService`, `SessionManager`, `AuthHandler` | T-12-14, T-41-43 |
| Posts (FR-08-16) | `PostService`, `PostHandler`, `RateLimiter` | T-05, T-15-22, T-32-33 |
| Feeds (FR-17-25) | `FeedService`, `TrendingService`, `SearchService` | T-24-28 |
| Profiles (FR-26-30) | `AuthService`, `ProfileHandler` | T-23, T-31 |
| Notifications (FR-31-35) | `NotificationService`, `NotificationRepository` | T-22, T-29-30, T-36 |
| Platform (FR-36-42, FR-49) | `Router`, `FileStore`, `DemoDataSeeder`, `Main` | T-34-40, T-60-61 |
| Media (FR-43-51) | `Mp4Validator`, `ImageValidator`, `ByteRange`, `MediaStore`, `MultipartParser`, `MediaHandler` | T-48-70 |
| Discovery (FR-46-48) | `FeedService`, `DiscoverHandler`, `PhotoHandler`, `HtmlRenderer` | T-71-73 |
| Auth styling (FR-50) | `HtmlRenderer`, `StaticAssets`, `MediaHandler` | T-74-76 |
| Security (NFR-01-06, NFR-17) | `PasswordHasher`, `HtmlEscaper`, `CsrfProtection`, `Validator` | T-01-11, T-41-47, T-56, T-64, T-70 |
