# Chatter Stream — Project Report

**Project title:** Chatter Stream: Lightweight Microblogging Platform  
**Type:** Project-Based Learning (PBL) submission  
**Technology:** Java 17, JDK-only web server, server-rendered HTML/CSS  
**Repository:** local `chatter-stream/`  
**Date:** 4 December 2026

---

## Abstract

Chatter Stream is a complete microblogging platform implemented using only the
Java Standard Edition. It supports accounts, short posts with replies, likes,
reposts, follows, profiles, hashtags, mentions, search, trending topics,
notifications, paginated feeds, MP4 video posts, photo sets, reels and an Explore
page, all through server-rendered HTML with no JavaScript. The system uses
`com.sun.net.httpserver.HttpServer` for HTTP,
`java.nio.file` for crash-safe file persistence, and `javax.crypto` for
PBKDF2WithHmacSHA256 password hashing. A layered architecture separates web
handlers, business services, repositories and domain models. Security controls
include per-session CSRF tokens on every POST, escape-before-linkify rendering,
server-side validation, constant-time comparisons, relative-only redirects, rate
limiting and defensive HTTP headers. The project includes a dependency-free test
runner with 76 tests, a multi-stage Dockerfile, cross-platform run scripts and
nine PBL documents. All 76 tests pass, and every required route was verified
against a live server.

**Keywords:** Java, microblogging, HTTP server, PBKDF2, CSRF, XSS, file
persistence, PBL.

---

## 1. Introduction

Social microblogging compresses public communication into short posts, replies
and lightweight reactions. A small implementation still needs identity,
authorisation, feed ordering, relationship management, notifications, search and
safe rendering. For a student, it is a realistic capstone because each feature is
individually understandable but the combination exposes architecture and
security trade-offs.

Chatter Stream was built under a strict pedagogical constraint: **the JDK only**.
No Spring, no servlet container, no ORM, no template engine, no JavaScript and no
package manager. The constraint is not an argument against frameworks. It is a
way to make the invisible visible: the project parses HTTP form bodies by hand,
sets cookies, hashes passwords, writes atomically, escapes HTML and compares CSRF
tokens in constant time. The resulting code is small enough to read end to end and
specific enough to defend in a viva.

The report describes the problem, compares existing systems, states objectives,
explains methodology and design, walks through key implementation decisions,
reports real test results, analyses security, and reflects on limitations and
future work.

---

## 2. Literature and existing systems

### 2.1 Microblogging and the 280-character form

Twitter popularised the short-post format and expanded its limit to 280
characters in 2017 to accommodate more languages. The limit is a design tool:
it encourages brevity, makes feeds scannable and bounds storage per post. Chatter
Stream adopts 280 characters both as a product constraint and as a simple,
testable validation boundary.

### 2.2 Comparison

| Dimension | Twitter / X | Mastodon | Chatter Stream |
|-----------|-------------|----------|----------------|
| Model | Centralised commercial network | Federated network of independent servers | Single small community server |
| Protocol | Proprietary HTTP APIs | ActivityPub federation | Plain HTML forms over HTTP |
| Identity | Global accounts | Account per instance (`@user@server`) | Local accounts, case-insensitive usernames |
| Post length | Platform-defined, larger for subscribers | Instance-defined (often 500) | Fixed 280 |
| Authentication | OAuth, 2FA, device sessions | OAuth/instance login, 2FA | PBKDF2 password + in-memory session |
| Real-time | Streaming APIs, push | Streaming API, federation delivery | Request/response only, newest-first polling |
| Media | Images, video, polls, spaces | Media, polls, custom emoji | Text only |
| Moderation | Central + community notes | Instance-level moderation | Rate limit and ownership checks; no admin tools |
| Technology | Large proprietary stack | Ruby on Rails, Sidekiq, PostgreSQL, Redis | Java 17, JDK HttpServer, TSV files |
| Scale target | Global | Federated | Classroom/demo |
| Learning value | Opaque | Complex distributed system | Transparent, inspectable end to end |

### 2.3 What was borrowed and what was rejected

**Borrowed:** the 280-character limit, follower graph, home/following feed
distinction, reply threads, reposts with attribution, hashtag discovery,
mention notifications and relative timestamps.

**Rejected for scope:** federation, media processing, recommendation algorithms,
end-to-end encryption, direct messages and moderation dashboards. Each would
add substantial surface area without strengthening the core learning outcomes.

### 2.4 Relevant standards and guidance

- HTTP/1.1 semantics (RFC 7230–7235) inform status codes and the POST/Redirect/GET
  pattern.
- RFC 6265 defines cookies; Chatter Stream uses `HttpOnly`, `SameSite=Lax`,
  `Path=/` and a seven-day `Max-Age`.
- RFC 8018 specifies PBKDF2; the implementation uses HMAC-SHA256 with 60,000
  iterations and a 16-byte random salt.
- OWASP guidance on CSRF, XSS and password storage shaped the security design.
- Java's `HttpServer`, `Files`, `MessageDigest` and `SecretKeyFactory` APIs are the
  only runtime dependencies.

---

## 3. Objectives

1. Build a usable microblogging application from the JDK alone.
2. Demonstrate secure credential storage and session management.
3. Prevent XSS and CSRF by construction, not by convention.
4. Persist all state reliably without a database or external service.
5. Implement a coherent social feature set: threads, likes, reposts, follows,
   mentions, hashtags, search, trending and notifications.
6. Keep the UI responsive and accessible with no JavaScript.
7. Verify behaviour with a substantial, dependency-free test suite.
8. Produce reproducible builds for Windows, Unix and Docker.
9. Document the work as a complete PBL package with diagrams and a viva guide.

Success was defined as all required features working live, 76/76 tests passing,
no compiler warnings, and a security review showing the specified controls.

---

## 4. Methodology

### 4.1 Approach

An incremental, test-supported waterfall with short feedback loops:

1. **Requirements and threat modelling** — enumerate features and abuse cases.
2. **Domain and storage design** — define models, invariants and file formats.
3. **Vertical slices** — build auth, then posting, then feeds, then social,
   then notifications/search, testing each layer as it lands.
4. **Adversarial verification** — write tests for boundary conditions and attack
   paths, then run the real server with curl and a cookie jar.
5. **Documentation** — derive diagrams and reports from the final code, not from
   an imagined design.

### 4.2 Phases and timeline

| Phase | Indicative week | Activities | Deliverable |
|-------|-----------------|------------|-------------|
| P1 Research | 1 | Microblogging study, Twitter/Mastodon comparison, JDK API review | Problem statement, scope |
| P2 Requirements | 1–2 | FR/NFR catalogue, threat model, acceptance criteria | Requirements specification |
| P3 Design | 2–3 | Layers, models, routes, file formats, security controls | Design document + Mermaid diagrams |
| P4 Core build | 3–4 | Models, repositories, atomic store, utilities, services | Compiling domain/service layer |
| P5 Web build | 4–5 | Router, sessions, CSRF, handlers, renderer, CSS | Working UI |
| P6 Social features | 5–6 | Threads, likes, reposts, follows, tags, mentions, notifications | Feature-complete app |
| P7 Verification | 6–7 | 76 tests, live curl checks, defect fixes | Test report |
| P8 Packaging | 7–8 | run scripts, Dockerfile, seed data, docs, presentation, viva | Complete submission |

### 4.3 Tools

- JDK 17+ (`javac`, `java`, `jar` not required)
- Any text editor / IDE (project itself has no IDE dependency)
- `curl` for live HTTP verification
- Git for version control
- Docker (optional, for container build)

No third-party Java libraries, test frameworks, build tools or client-side
runtimes were used.

---

## 5. System design

The full design, including six Mermaid diagrams, is in
[`design.md`](design.md). This section summarises the important decisions.

### 5.1 Layering

- **Web:** `Router`, feature handlers (`DiscoverHandler`, `PhotoHandler`,
  `MediaHandler` included), `HtmlRenderer`, `SessionManager`, `CsrfProtection`,
  `FormParser`, `MultipartParser`, `StaticAssets`, `RequestContext`.
- **Service:** `AuthService`, `PostService`, `FeedService`,
  `NotificationService`, `SearchService`, `TrendingService`, `RateLimiter`,
  plus the `AppServices` composition root and `DemoDataSeeder`.
- **Media:** `Mp4Validator`, `ImageValidator`, `ByteRange`, `MediaStore`.
- **Repository:** `UserRepository`, `PostRepository`,
  `NotificationRepository`.
- **Domain/utilities:** `User`, `Post`, `Notification`, hashing, escaping,
  validation, parsing, TSV and atomic file I/O.

Handlers never touch repositories. This is enforced by convention and by the
constructor signatures: handlers receive only `RequestContext`/services.

### 5.2 Data model

Users store a PBKDF2 hash and salt, a bio and two id sets (following,
followers). Posts store author, content, timestamps, optional `parentId`, optional
`repostOfId`, a liked-by id set, optional video metadata (id, duration, size) and
up to four image ids. Notifications store recipient, actor, type, optional post
and read state. Reposts are wrappers, not copies, so original counts and
authorship remain intact. Deleting a post cascades to replies and reposts and
removes its managed media files.

### 5.3 Persistence

Data lives in memory for fast reads and is written to three escaped TSV files
after every change. Writes use a temp file and a same-directory move. This is
simple, inspectable and crash-safe at the record/file level.

### 5.4 Request flow

`Router` applies headers, resolves the session, parses query/form data, checks
CSRF on POST, dispatches to a handler, maps exceptions to friendly pages, and
returns either HTML or a 303 redirect. Flash messages are stored in the session
and consumed exactly once.

### 5.5 UI

A single `HtmlRenderer` produces a responsive two-column layout (feed + sidebar),
card-style posts, avatar circles coloured deterministically from the username,
relative times, accessible forms, and a mobile breakpoint. All CSS is embedded;
there is no JavaScript.

---

## 6. Implementation

### 6.1 Password hashing

`PasswordHasher` generates a 16-byte salt with `SecureRandom`, derives a 256-bit
key with PBKDF2WithHmacSHA256, and compares with `MessageDigest.isEqual`:

```java
byte[] salt = new byte[SALT_BYTES];
RANDOM.nextBytes(salt);
byte[] derived = derive(password, salt); // PBEKeySpec(..., 60_000, 256)
return new HashedPassword(
        Base64.getEncoder().encodeToString(derived),
        Base64.getEncoder().encodeToString(salt));

// verify
byte[] actual = derive(password, Base64.getDecoder().decode(salt));
byte[] expected = Base64.getDecoder().decode(expectedHash);
return MessageDigest.isEqual(actual, expected);
```

The salt and hash are stored as separate TSV fields. Plaintext passwords exist
only in the request body and method arguments; they are never logged or written.

### 6.2 Escape first, linkify second

XSS safety depends on ordering. `HtmlEscaper.escape` converts `& < > " '` to
entities. `escapeAndLinkify` then runs a constrained regex over the **escaped**
string and wraps only `@[A-Za-z0-9_]{3,20}` and `#[A-Za-z0-9_]{1,50}`. An
attacker's `<` is already `&lt;`, and generated anchors contain only a safe
alphabet.

```java
String escaped = escape(raw);
Matcher matcher = TAG_OR_MENTION.matcher(escaped);
// @alice -> <a href="/u/alice">@alice</a>
// #java  -> <a href="/tag/java">#java</a>
return out.toString().replace("\n", "<br>");
```

This also avoids the classic mistake of linkifying first and then escaping the
anchor markup.

### 6.3 CSRF enforcement in one place

Every POST body is parsed by the router, and the submitted `_csrf` value is
compared with the session token before dispatch:

```java
if ("POST".equals(method)
        && !CsrfProtection.isValid(session, form.get(CsrfProtection.FIELD))) {
    renderError(ctx, 403, "Security check failed. Please refresh...");
    return;
}
```

`CsrfProtection.isValid` uses `MessageDigest.isEqual`. Because enforcement is
central, no handler can forget it. Login rotates the session token, so an
attacker who knew the anonymous token cannot reuse it after authentication.

### 6.4 Validation and redirects

`Validator` centralises username, password, post, bio, tag and search rules.
`requirePostContent` trims, rejects blank and enforces 280 characters.
`safeRedirect` accepts only paths starting with a single `/`, rejecting
`//host`, backslashes, schemes, CR/LF and `://`. Handlers pass every `next` value
through it.

### 6.5 Rate limiting

`RateLimiter` keeps a deque of timestamps per user. A request removes entries
older than ten minutes; if 20 remain, it is rejected. The 21st post shows a
friendly flash and redirects rather than producing an error page. Reposts use the
same limiter.

### 6.6 Posts, threads and reposts

`PostService` validates ownership, resolves reply targets (a reply to a repost
targets the original), and emits REPLY and MENTION notifications. Mentions of the
parent author are suppressed because that user already receives a REPLY.
`FeedService` turns wrappers into `FeedItem`s containing the displayed post, the
original author, the reposter, reply-target username, counts and viewer-specific
permissions. Thread traversal climbs to the root and walks all descendants in
chronological order.

### 6.7 Feed pagination

All feeds use a fixed page size of 10. The service filters unrenderable posts,
sorts by `createdAt` descending with an id tiebreaker, computes total pages,
clamps the requested page, then builds only the current slice. This makes
`?page=999` return the last page rather than an empty page or an exception.

### 6.8 Atomic persistence

```java
Files.write(temp, lines, UTF_8, CREATE_NEW, WRITE);
try {
    Files.move(temp, file, ATOMIC_MOVE, REPLACE_EXISTING);
} catch (IOException atomicFailure) {
    try {
        Files.move(temp, file, REPLACE_EXISTING); // same-directory rename
    } catch (IOException fallbackFailure) {
        fallbackFailure.addSuppressed(atomicFailure);
        throw fallbackFailure;
    }
}
```

Repositories serialise all records while holding their lock, write the snapshot,
and release. Loaders skip malformed lines and comments. The fallback was added
after Windows/OneDrive rejected atomic replacement of an existing file; it keeps
the replace-as-one-operation property on that platform.

### 6.9 Composition and startup

`Main` resolves the port (arg → `PORT` → 8080), resolves the data, asset and
seed-media directories (`CHATTER_DATA_DIR`, `CHATTER_ASSETS_DIR`,
`CHATTER_SEED_MEDIA_DIR`), creates `AppServices`, runs the versioned seeder,
binds `0.0.0.0`, starts a fixed thread pool, prints the banner with localhost
and LAN URLs, and tries `Desktop.browse` inside a headless-safe try/catch.
`AppServices` wires repositories → notification service →
auth/post/feed/search/trending services plus the media store, so dependencies are
explicit and testable.

### 6.10 Media pipeline

Video and photo uploads are additive and do not bypass the service layer.
`MultipartParser` streams each file part to a temp file, `MediaStore` validates
and renames it with a UUID, and `PostService` persists only the generated id and
metadata. `Mp4Validator` requires an ISO base media `ftyp` box and walks the box
tree for `moov/mvhd`, handling 64-bit sizes, boxes that run to end-of-file and a
`moov` box placed after `mdat`. `ImageValidator` sniffs JPEG, PNG and WebP
signatures rather than trusting extensions. `ByteRange` implements the single
range forms browsers send. `MediaHandler` serves `206`/`416` responses with
`Accept-Ranges`, `Content-Range`, exact lengths and `video/mp4`. The auth
background is served from a fixed whitelist, with a CSS gradient fallback if the
PNG is missing. Seeding copies `seed-media/*.mp4` and `seed-media/images/*` into
managed storage on first run and never fails when they are absent.

---

## 7. Testing

### 7.1 Strategy

- **Unit-level tests** for utilities (hashing, validation, escaping, parsing,
  time formatting).
- **Service tests** for every business rule, using fresh temp repositories.
- **Persistence tests** that write, then construct new repositories from disk.
- **HTTP integration tests** with a real `HttpServer` on an ephemeral port,
  handling cookies and CSRF tokens like a browser.

The custom `TestRunner` provides `assertTrue`, `assertEquals`, `assertContains`,
`assertThrows` and a summary; failures do not stop the run; the process exits 1
if anything fails.

### 7.2 Coverage

76 tests across security, accounts, posts, feeds, social graph, notifications,
persistence, HTTP, media, discovery and auth styling. The full
input/expected/actual table is in [`test-report.md`](test-report.md). Highlights:

- 280 accepted, 281 rejected; blank rejected.
- Duplicate usernames rejected case-insensitively.
- Edit/delete permissions enforced.
- Like/follow toggles keep counts and both sides consistent.
- Feed ordering and pagination, including out-of-range clamping.
- Hashtag/mention extraction with e-mail false-positive protection.
- XSS payload escaped while hashtags/mentions still link.
- CSRF-less POST returns 403 and creates no user.
- Rate limit allows 20 and rejects 21.
- Persistence reload restores users, posts, likes, follows and notifications.
- No `.tmp-` files remain after atomic writes.
- Security headers present; no `<script>` in output.
- External `next` redirect rejected.
- MP4 signature and `moov`-at-EOF duration parsing, including malformed files.
- 50 MB / 180 s limits, five-upload rate limit and image count/size limits.
- Multipart video and photo uploads, including CSRF rejection.
- Byte-range `206`, `416`, traversal rejection and file deletion.
- Versioned seed replacement, missing-media fallback, Explore sections, reels
  pagination, profile video filter and the auth background headers.
- Escaped entities (`&#39;`, `&amp;`) are not linkified as hashtags.

### 7.3 Live verification

The server was started, reseeded from the old Java-themed data, and exercised
with curl and a cookie jar. All required endpoints returned the expected status;
registration/login used real CSRF tokens; a POST without a token returned 403;
an external open-redirect attempt landed on `/u/alice`; an XSS payload rendered
escaped. Media checks covered a real 10-second MP4 upload (`303`), full
`GET /media/{id}` (`200`, `video/mp4`, `Accept-Ranges`), a byte range
(`206`, `Content-Range: bytes 100-199/991017`), a text file disguised as MP4 and
a 51 MB file (both rejected without a post), `/img/{id}` (`200`, `image/png`),
`/photo/{id}` (`200`), `/explore`, `/reels` and the auth background. The full
sequence is recorded in the test report.

### 7.4 Results

```text
Tests run: 76
Passed:    76
Failed:    0
Result:    PASS
```

Compilation with `-Xlint:all` and `--release 17` produced no warnings. Live
verification found and fixed the Windows atomic-move defect described in
section 10 and the entity-linkification defect described below.

### 7.5 Defects found during verification

1. **Windows/OneDrive atomic move** — `ATOMIC_MOVE` failed when replacing an
   existing TSV. `FileStore` now falls back to a same-directory replace.
2. **Entity linkification** — an escaped apostrophe (`&#39;`) was scanned as
   `#39`. `HtmlEscaper` now consumes HTML entities before looking for hashtags
   and mentions, and a regression test covers it.

---

## 8. Results

### 8.1 Functional outcomes

| Capability | Result |
|------------|--------|
| Account lifecycle | Register/login/logout work; duplicate and bad credentials handled |
| Chat lifecycle | Create, edit (edited marker), delete own, 280 enforcement, rate limit |
| Conversations | Root + nested replies, correct reply-to labels, cascade delete |
| Reactions | Like/unlike counts and state; repost wrapper with attribution |
| Feeds | Global/following, newest first, 10/page, safe clamping |
| Profiles | Bio edit, counts, owner-only controls, follow/unfollow |
| Discovery | Hashtag pages, trending top 5 for 24 h, who-to-follow 3, search |
| Media | MP4 and 1-4 photo uploads, duration badges, `/media` byte ranges, `/img`, `/photo` |
| Reels & Explore | Scroll-snap reels, 5/page, profile video tab, six-section Explore |
| Auth styling | Frosted card over bundled background with gradient fallback |
| Notifications | LIKE/REPLY/MENTION/FOLLOW, unread badge, mark all read |
| Persistence | Reload restores all tested state; atomic files; media survives restart |
| Operations | `/health`, port override, LAN bind, Dockerfile, scripts |

### 8.2 Quality outcomes

- 76/76 tests, exit code 0.
- No compiler warnings under `-Xlint:all`.
- Every handler goes through a service; repositories are not imported by `web`.
- No TODO, placeholder method or pseudo-code in source.
- Documentation includes layered, ER, class, two sequence and use-case diagrams.

### 8.3 Performance observations

On the seeded demo dataset, page responses are served in memory and completed
well under a second during curl checks; no formal load test was performed. The
design is intentionally not optimised for large scale: whole-file saves and
in-memory sorting define its practical ceiling. See limitations.

---

## 9. Security analysis

### 9.1 Threat model

Assume a remote, unauthenticated attacker who can submit arbitrary form data and
who may have a valid low-privilege account. The assets are other users'
passwords, sessions, private notification data and the integrity of public
content. The server and its file system are trusted; the network is not
confidential (HTTP only in the local demo).

### 9.2 Controls and residual risk

| Threat | Control | Residual risk |
|--------|---------|---------------|
| Credential theft from disk | PBKDF2-HMAC-SHA256, 60k iterations, 16-byte salt | 60k is modest by 2026 standards; raise for production |
| Password timing | `MessageDigest.isEqual` | Network jitter dominates; acceptable |
| Session theft via XSS | HttpOnly cookie, escape-first rendering, CSP | A browser extension or server compromise is out of scope |
| CSRF | Per-session synchronizer token, central check, SameSite=Lax | Token exposed if the page itself is compromised |
| Session fixation | New token on login | Old session may remain if login is abandoned; it is anonymous |
| Stored XSS | Escape then constrained linkify; no raw HTML input | Rich text is not supported, by design |
| Reflected XSS | All query values escaped; search rendered through renderer | None known in covered paths |
| Open redirect | Relative single-slash allowlist | Legitimate-looking internal paths are allowed, as intended |
| SQL injection | No SQL; TSV escaping | Tab/newline injection escaped; no query language |
| Brute force | Generic login errors; rate limit only on posting | No login throttling/2FA; production gap |
| Spam | 20 posts/10 min per user | No per-IP limit, no content moderation |
| Clickjacking | `X-Frame-Options: DENY`, CSP frame-ancestors none | None for modern browsers |
| MIME sniffing | `nosniff` | None |
| Data exposure via caching | `Cache-Control: no-store` | Browser history still exists |
| Request flooding | 1 MiB body cap | No connection/request rate limit at HTTP layer |
| Log leakage | Passwords/tokens never logged; only exception class | Stack traces may contain internal paths |

### 9.3 Security positives

- The CSRF check executes **before** routing, so new handlers inherit protection.
- Redirect validation is centralised and tested with protocol-relative, scheme,
  backslash and CRLF payloads.
- The HTML renderer has no "raw HTML" escape hatch for user content.
- Reposts cannot be edited and target the original, removing a spoofing vector.
- Only the owner sees edit/delete/bio controls, and the server re-checks.
- Login failures do not reveal whether a username exists.

### 9.4 Production hardening recommendations

1. Terminate TLS and add `Secure` to session cookies.
2. Add login rate limiting and optional two-factor authentication.
3. Raise PBKDF2 iterations and store an algorithm/version prefix for migration.
4. Add per-IP request throttling and a reverse-proxy body limit.
5. Replace in-memory sessions with a shared store if running multiple instances.
6. Add audit logging (without secrets) and a moderation/reporting workflow.
7. Add dependency scanning even though the runtime dependencies are only the JDK.
8. Add security headers `Permissions-Policy` and HSTS behind TLS.

---

## 10. Challenges and learnings

### 10.1 Windows/OneDrive atomic replacement

The first live start failed during seeding with `AccessDeniedException` when
moving a temp file over an existing `users.tsv`. The atomic move worked in temp
directories but not in the OneDrive-synced project folder. **Learning:** "atomic
write" is a platform contract, not a one-line guarantee. The fix attempts the
atomic move, then a same-directory replace rename, and preserves both failures if
neither works. The test suite now checks for leftover temp files.

### 10.2 Escape/linkify ordering

Early reasoning about hashtag links naturally suggests "find links, then escape
the rest". That is error-prone. Reversing the order — escape the entire body,
then wrap a constrained alphabet — made XSS safety a property of the code rather
than a careful review. **Learning:** security properties are easier to prove when
the safe transformation happens first.

### 10.3 Session rotation versus CSRF

Rotating the session on login protects against fixation but also changes the
CSRF token. The anonymous session's token validates the login POST; the new
session then gets a new token and flash. Getting the cookie and flash onto the
new session required an explicit `SessionManager.login` return value instead of
mutating the old object. **Learning:** session lifecycle and CSRF lifecycle are
coupled; design them together.

### 10.4 Ordering at millisecond resolution

Two posts created in the same millisecond can tie. Services use an `AtomicLong`
that returns `max(now, previous + 1)`, guaranteeing a total order without a
database sequence. **Learning:** deterministic ordering needs an explicit
tiebreaker, especially in tests.

### 10.5 Pagination with filtered reposts

A repost wrapper whose original was deleted must not consume a page slot.
`FeedService` filters unrenderable posts **before** computing pages, then clamps
the page. **Learning:** calculate pagination on the final visible collection, not
the raw collection.

### 10.6 Thread traversal

A reply can be opened directly. The thread view must climb to the root and then
collect all descendants, not just direct children. A visited set prevents cycles
from corrupt data. **Learning:** model conversations as a graph walk with
defensive bounds.

### 10.7 No JavaScript means no client-side character count

Without JS, the textarea uses `maxlength` as a hint, but the server is the real
authority. Tests pin the 280 boundary. **Learning:** progressive enhancement is
the default; validation must never depend on the client.

### 10.8 Test isolation

Tests share static JVM state only in `PasswordHasher.RANDOM`; everything else is
per-environment. Each test gets a temp directory and HTTP tests use port 0.
**Learning:** isolation is cheaper than debugging order-dependent failures.

### 10.9 Build portability

Windows classpath separator (`;`), Unix (`:`), and Git Bash differences required
care in `run.sh`/`run.bat`. Argfiles avoid command-line length limits.
**Learning:** "works on my machine" is a build-script problem as much as a code
problem.

---

## 11. Limitations

1. **Single process, in-memory state.** No clustering, no shared cache, no live
   feed push. Restart logs users out.
2. **Whole-file persistence.** Each change rewrites a file. Suitable for a demo,
   not millions of records.
3. **Cross-file consistency.** The three files are saved independently; a crash
   between saves is possible. There is no write-ahead log or transaction.
4. **Local-disk media.** No transcoding, thumbnails, CDN, virus scanning or
   object storage. Videos must already be browser-friendly H.264/AAC MP4 files.
5. **No polls, DMs, bookmarks, lists or federation.**
6. **Basic moderation.** Ownership checks and rate limits only; no reporting,
   blocking, admin console or content filters.
7. **Limited account recovery.** No email verification, password reset or 2FA.
8. **No formal accessibility certification.** Semantic HTML, labels and focus
   styles are present, but no screen-reader audit was performed.
9. **No load, soak or penetration testing.** Security was verified by design
   review and targeted tests, not by a professional assessment.
10. **HTTP only for the demo.** TLS, HSTS and `Secure` cookies are deployment
    responsibilities.
11. **Timestamps and trending depend on the system clock.**
12. **Search is substring-based.** No ranking, stemming or token index.
13. **Docker image not built locally** because Docker is unavailable on the
    verification machine; the Dockerfile is standard multi-stage and uses the
    same commands that were verified natively.

---

## 12. Future scope

1. **Repository abstraction + SQLite/PostgreSQL** implementations, keeping the
   service layer unchanged; add migrations and transactions.
2. **Live updates** with Server-Sent Events or WebSockets (would introduce a
   deliberate JavaScript exception, or use HTTP streaming with HTML fragments).
3. **Media hardening**: server-side transcoding, thumbnails, re-encoding,
   antivirus scanning and object storage with a CDN.
4. **Account security**: email verification, password reset, 2FA, session list
   and remote logout, login throttling.
5. **Moderation**: reporting, blocking, mute words, admin roles, audit log.
6. **Richer discovery**: ranked search, tag following, local trends, mentions
   autocomplete (requires JS or a separate endpoint).
7. **Federation** via ActivityPub (substantial protocol and security work).
8. **Observability**: structured logs, metrics, health details, tracing.
9. **Accessibility and i18n**: WCAG audit, keyboard-only flows, RTL, translations.
10. **Testing depth**: property-based tests for parsers, fault injection for
    atomic writes, concurrency stress tests, Playwright screenshot tests if a
    browser test harness is permitted.
11. **Deployment**: reverse proxy with TLS, container health checks, backups,
    multi-instance session store.

---

## 13. Conclusion

Chatter Stream shows that a credible microblogging platform can be built with
the Java standard library alone. The project delivers the full expected social
surface — accounts, chats, threads, likes, reposts, follows, hashtags, mentions,
search, trending, notifications, video posts, photo sets, reels and Explore —
behind a responsive, JavaScript-free UI. It also takes security seriously:
passwords are salted and stretched, sessions are rotated, every POST is
CSRF-checked, uploads are signature-checked, streamed and renamed, content is
escaped before decoration, redirects are constrained to the site, and posting
and uploads are rate-limited. Persistence is deliberately simple but crash-safe,
and 76 automated tests plus a live curl walkthrough substantiate the claims.

The main lesson is architectural: constraints clarify design. Without a
framework, every boundary becomes explicit — routing, validation, persistence,
rendering and security. The resulting system is small enough to explain in a
viva and complete enough to use. The documented limitations point to a clear
next step: keep the service layer and swap the repositories, sessions and
delivery mechanism for production-grade components.

---

## 14. References

1. Fielding, R. T. (2000). *Architectural Styles and the Design of Network-based
   Software Architectures*. Doctoral dissertation, University of California,
   Irvine.
2. Internet Engineering Task Force. (2014). *RFC 7230–7235: HTTP/1.1*.
   https://www.rfc-editor.org/rfc/rfc7231
3. Internet Engineering Task Force. (2011). *RFC 6265: HTTP State Management
   Mechanism*. https://www.rfc-editor.org/rfc/rfc6265
4. Internet Engineering Task Force. (2017). *RFC 8018: PKCS #5: Password-Based
   Cryptography Specification Version 2.1*.
   https://www.rfc-editor.org/rfc/rfc8018
5. OWASP Foundation. *Cross-Site Request Forgery Prevention Cheat Sheet*.
   https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html
6. OWASP Foundation. *Cross Site Scripting Prevention Cheat Sheet*.
   https://cheatsheetseries.owasp.org/cheatsheets/Cross_Site_Scripting_Prevention_Cheat_Sheet.html
7. OWASP Foundation. *Password Storage Cheat Sheet*.
   https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html
8. Oracle. *Java 17 API: com.sun.net.httpserver.HttpServer*.
   https://docs.oracle.com/en/java/javase/17/docs/api/jdk.httpserver/com/sun/net/httpserver/HttpServer.html
9. Oracle. *Java 17 API: java.nio.file.Files*.
   https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/nio/file/Files.html
10. Oracle. *Java 17 API: javax.crypto.SecretKeyFactory*.
    https://docs.oracle.com/en/java/javase/17/docs/api/java.base/javax/crypto/SecretKeyFactory.html
11. Twitter. (2017). *Giving you more characters to express yourself*.
    https://blog.twitter.com/official/en_us/topics/product/2017/Giving-you-more-characters-to-express-yourself.html
12. Mastodon. *ActivityPub documentation*.
    https://docs.joinmastodon.org/spec/activitypub/
13. Gamma, E., Helm, R., Johnson, R., & Vlissides, J. (1994). *Design Patterns:
    Elements of Reusable Object-Oriented Software*. Addison-Wesley.
14. Bloch, J. (2018). *Effective Java* (3rd ed.). Addison-Wesley.
