# Problem Statement

## 1. Background

Microblogging platforms reduce publishing to its smallest useful unit: a short
message, a reaction, a follow. That small surface still exercises almost every
part of a modern web application: identity, sessions, input validation, data
modelling, feed ordering, pagination, concurrency, persistence, search and
security. Building such a platform is therefore a strong Project-Based Learning
(PBL) vehicle for intermediate Java.

Most tutorials implement this kind of application with a web framework, an ORM,
a template engine and a package manager. Those tools are valuable in industry,
but they hide the mechanisms students are meant to learn: how an HTTP request is
parsed, how a session cookie is issued and rotated, how a password hash is
derived, how a route is dispatched, how HTML is escaped, and how data survives a
restart.

**Chatter Stream** takes the opposite approach. It is a complete microblogging
platform implemented with **Java 17 and the JDK only**: `com.sun.net.httpserver`
for HTTP, `java.nio.file` for persistence, `javax.crypto` for password hashing,
and Java text blocks for server-rendered HTML and CSS. No frameworks, no external
JARs, no JavaScript, no Node, no Python.

## 2. Problem

> How can a small, realistic social microblogging platform be designed and
> implemented using only the Java standard library, while still providing secure
> authentication, safe rendering, reliable file persistence, responsive UI,
> useful feeds and a fully automated test suite?

The problem has four dimensions:

1. **Functional** — accounts, posts, replies, likes, reposts, follows, hashtags,
   mentions, search, notifications, trending and pagination must all work
   together coherently.
2. **Security** — untrusted text must never become executable markup; passwords
   must never be stored or logged in plain text; state-changing requests must be
   CSRF-protected; redirects must stay on-site.
3. **Reliability** — a crash during a write must not leave a half-written data
   file; concurrent requests must not corrupt collections; restarting must
   restore all state.
4. **Pedagogical** — the code must be readable, documented and testable, with a
   clear layered architecture and no hidden magic.

## 3. Objectives

| ID | Objective | How it is achieved |
|----|-----------|--------------------|
| O-01 | Implement a working microblogging web application | JDK HTTP server, server-rendered HTML, 20 route patterns |
| O-02 | Provide secure account handling | PBKDF2WithHmacSHA256, random salt, constant-time compare, HttpOnly session cookie |
| O-03 | Protect user-generated content from XSS | Escape-first rendering, constrained linkification, CSP headers |
| O-04 | Protect state-changing requests from CSRF | Per-session token, hidden field, 403 rejection before handler dispatch |
| O-05 | Persist data reliably without a database | Thread-safe repositories, escaped TSV, atomic temp-file replacement |
| O-06 | Deliver a complete social feature set | Threads, likes, reposts, follows, hashtags, mentions, notifications, search, trending |
| O-07 | Keep the UI usable on desktop and mobile | Embedded responsive CSS, semantic HTML, form-only interactions |
| O-08 | Verify behaviour automatically | Custom test runner, 76 tests, real HTTP integration checks |
| O-09 | Document the project as a PBL submission | Nine Markdown documents including diagrams and a full report |
| O-10 | Make deployment reproducible | `run.sh`, `run.bat`, multi-stage Dockerfile, `/health` endpoint |

## 4. Scope

### In scope

- Registration, login, logout and session management.
- Public chats with a 280-character limit.
- Edit/delete own chats, replies and thread views.
- Like/unlike, repost, follow/unfollow.
- Global and following feeds with 10-per-page pagination.
- Profiles with bio, counts, post lists and a video-only tab.
- One optional MP4 per chat (50 MB, under 3 minutes) and up to four photos.
- Scroll-snap reels, photo detail pages and a six-section Explore page.
- Hashtag pages, mention notifications, trending tags, who-to-follow.
- Search across users, chats and hashtags.
- Notification centre with unread badge and mark-all-read.
- File-backed persistence with versioned first-run demo seed and bundled media.
- Styled login/register screens with a bundled background and gradient fallback.
- Friendly 404/error pages, flash messages, health endpoint.
- Automated tests, scripts, Dockerfile and documentation.

### Out of scope

- Email verification, password reset, two-factor authentication.
- Polls, voice notes, live streaming, video transcoding and thumbnails.
- Direct messaging, groups, lists, bookmarks.
- Federation (ActivityPub), mobile native clients, public API keys.
- Moderation dashboards, reporting workflows, spam detection beyond rate limits.
- Multi-node clustering, distributed cache, database migrations.
- Full production observability (metrics, tracing, log aggregation).

These exclusions keep the project achievable in one academic cycle while leaving
clear extension points documented in the project report.

## 5. Target users

| Persona | Needs | How Chatter Stream serves them |
|---------|-------|-------------------------------|
| **Curious newcomer** | A low-friction way to read and join conversations | Public global feed, obvious sign-up, demo login, friendly empty states |
| **Casual poster** | Quick posting, replies, reactions | One composer, 280 characters, like/reply/repost buttons, relative times |
| **Community regular** | Follow people, filter noise, get notified | Following feed, follow suggestions, unread badge, notification centre |
| **Security-aware learner** | See how protections actually work | Visible CSRF fields, escaped output, documented hashing and headers |
| **Instructor / evaluator** | Verify claims quickly | 76 tests, seed accounts, live routes, test report with inputs and outputs |
| **Operator** | Run and probe the service | Port override, `PORT`, `/health`, Docker volume, atomic files |

## 6. Expected outcomes

1. A student can start the application with `javac` and `java` on a clean JDK 17
   installation, without downloading a single dependency.
2. All required features are usable through plain HTML forms and links, with no
   JavaScript.
3. A reviewer can create an account, post, reply, like, repost, follow, search,
   edit a bio, read notifications and see trending hashtags in one session.
4. An attacker cannot inject script through a post, bio, username, search
   parameter or hashtag; cannot submit a POST without the session CSRF token;
   cannot redirect the app to an external site through the `next` parameter; and
   cannot recover a password from the data files.
5. Restarting the process preserves users, posts, likes, follows and
   notifications, and a crash during a write leaves either the old or the new
   complete file.
6. `run.sh` / `run.bat` / `docker build` fail loudly when tests fail, so broken
   code is never presented as working.

## 7. Success criteria

| Criterion | Measure |
|-----------|---------|
| Feature completeness | Every FR in `requirements.md` is implemented and reachable |
| Test success | 76/76 automated tests pass, exit code 0 |
| Live verification | All required routes return the expected status and content |
| Security | CSRF-less POST returns 403; XSS payload renders escaped; external redirect rejected |
| Persistence | Data reload test passes; no temporary files remain after writes |
| Portability | Unix and Windows scripts plus a JDK 17 Docker image |
| Documentation | Nine docs present, including ER/class/sequence/use-case diagrams |
| Code quality | Compiles with `-Xlint:all` without warnings, Javadoc on public classes |
