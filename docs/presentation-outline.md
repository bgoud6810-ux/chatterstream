# Presentation Outline

**Chatter Stream: Lightweight Microblogging Platform**  
Suggested length: 10–12 minutes, plus 3–5 minutes of questions.

The deck follows a simple arc: the problem, the constraint, the design, a live
demo, the security story, the evidence, and the reflection. Each slide lists the
point to make and the visual to show. Mermaid sources are provided where a
diagram is useful; render them with any Mermaid-capable Markdown viewer or
recreate them in the slide tool.

---

## Slide 1 — Title

**Chatter Stream**  
*Lightweight microblogging with nothing but Java 17 and the JDK.*

- Your name, course, date.
- One-line subtitle: "Accounts, chats, replies, likes, reposts, follows,
  hashtags, mentions, search, trending, notifications — no frameworks, no
  JavaScript."

**Speaker note:** "This is a complete microblogging platform, not a prototype.
Everything runs from `javac` and `java`."

**Visual:** product wordmark and a screenshot of the home feed
(`docs/screenshots/home-feed.png`).

---

## Slide 2 — Problem and motivation

**Why microblogging, and why without a framework?**

- A tiny product surface still exercises identity, sessions, validation, feeds,
  pagination, concurrency, persistence and security.
- Frameworks hide exactly the mechanisms a student should learn.
- The brief forbids frameworks, external JARs and JavaScript.

**Three questions the project answers:**

1. Can a credible social app fit in the JDK?
2. Can security be correct by construction rather than by review?
3. Can data survive a crash without a database?

**Visual:** three icons — HTTP, lock, disk — with a crossed-out framework logo.

---

## Slide 3 — Scope and features

**What a visitor can do**

- Register, log in, log out.
- Publish a 280-character chat; edit or delete their own.
- Reply in threads, like/unlike, repost.
- Follow/unfollow, edit a bio, browse profiles with a video-only tab.
- Attach one MP4 (50 MB, under 3 minutes) or up to four photos to a chat.
- Watch scroll-snap reels, open photo detail pages and browse `/explore`.
- Explore hashtags, mentions and trending topics.
- Search people, chats and tags.
- Read notifications with an unread badge and mark all read.

**What is intentionally out of scope**

- Transcoding, DMs, federation, password reset, 2FA, moderation dashboards.

**Speaker note:** "Every listed feature is reachable through plain HTML forms and
links. There is no client-side JavaScript anywhere."

**Visual:** annotated screenshot or a simple feature map.

---

## Slide 4 — Technology constraints

| Area | Choice | Why |
|------|--------|-----|
| HTTP | `com.sun.net.httpserver.HttpServer` | In the JDK, no container |
| HTML/CSS | Java text blocks / `HtmlRenderer` | Server-rendered, no JS |
| Persistence | `java.nio.file` + escaped TSV | Human-readable, no DB |
| Crypto | `javax.crypto` PBKDF2 | Standard, no BCrypt dependency |
| Tests | Custom `TestRunner` | No JUnit allowed |
| Build | `javac`, `run.sh`, `run.bat`, Docker | Reproducible, zero deps |

**Speaker note:** "The only runtime dependency is the Java platform itself."

**Visual:** dependency diagram with a single node: `JDK 17`.

---

## Slide 5 — Architecture

**Layered monolith, dependencies point inward**

```text
web  →  service  →  repository  →  model
          ↓             ↓
        util        util / data files
```

- **Web:** router, sessions, CSRF, handlers, renderer.
- **Service:** business rules, feeds, search, trending, notifications, rate limit.
- **Repository:** thread-safe collections plus atomic TSV persistence.
- **Model/utilities:** pure data and reusable helpers.

**Key rule:** handlers never import repositories; services never import HTTP or
HTML.

**Visual:** layered architecture diagram from `design.md` (the `flowchart TB`
block).

---

## Slide 6 — Data model and persistence

**Entities**

- `User` — id, username (unique), hash, salt, bio, following, followers.
- `Post` — id, author, content, timestamps, `parentId`, `repostOfId`, liked-by.
- `Notification` — recipient, actor, type, optional post, read flag.

**Design choices**

- Reposts are wrappers, so the original keeps its author, likes and replies.
- Deleting a root cascades to replies and repost wrappers.
- Likes and follows are id sets for O(1) checks.
- Three escaped TSV files, written atomically after each change.

**Visual:** ER diagram from `design.md`.

**Speaker note:** "The files are human-readable. Open `data/posts.tsv` and you can
see every chat, including escaped newlines and tabs."

---

## Slide 7 — Live demo: the core loop

**Demo script (about 3 minutes)**

1. Open `http://localhost:8080` logged out; show the public global feed.
2. Log in as `demo` / `demo123`; point out the unread badge.
3. Post: `Trying Chatter Stream for the first time #java @alice`.
4. Show the new card at the top; click `#java` and `@alice`.
5. Like the post; open the thread; reply.
6. Open the profile, show counts, follow `bob`.
7. Open `/notifications`; mark all read; badge clears.

**Fallback if the network is unavailable:** use the recorded screenshots and the
test report's live verification table.

**Visual:** live browser window (or screenshots).

---

## Slide 8 — Live demo: discovery and safety

**Demo script (about 2 minutes)**

1. Search `security`; show people, chats and tags.
2. Open a tag page and page 2 of the global feed.
3. Open `/explore` and `/reels`; seek a video to show byte-range streaming.
4. Upload a photo set and a short MP4; show the grid and duration badge.
5. Try to open another user's edit URL; show the friendly 403.
6. Submit a post containing `<script>alert('xss')</script>`; show it rendered as
   text.
7. Submit a form with the hidden `_csrf` field removed; show the 403 page.
8. Upload a renamed text file as `.mp4`; show the rejection message.
9. Show `/health` returning `OK`.

**Speaker note:** "The next two slides explain why those last three checks pass."

**Visual:** split screen: escaped payload and CSRF error page.

---

## Slide 9 — Security design

| Threat | Control |
|--------|---------|
| Password theft | PBKDF2-HMAC-SHA256, 60k iterations, 16-byte random salt |
| Timing attacks | `MessageDigest.isEqual` for hashes and CSRF tokens |
| Session theft | `HttpOnly`, `SameSite=Lax`, 7-day cookie |
| Session fixation | New session token on login |
| CSRF | Per-session token, hidden field, central 403 before dispatch |
| XSS | Escape first, then linkify a constrained alphabet; CSP |
| Open redirect | Single-slash relative-path allowlist |
| Spam | 20 posts/reposts and 5 video uploads per user per 10 minutes |
| Malicious upload | Streamed to disk, signature-sniffed, size/duration capped, UUID-renamed |
| Path traversal | Media ids re-validated; static files only from a whitelist |
| Clickjacking / sniffing | `X-Frame-Options: DENY`, `nosniff`, `no-store` |

**Speaker note:** "Two properties matter most: the CSRF check runs before routing,
so new handlers inherit it, and user text is escaped before any link markup is
added."

**Visual:** threat → control table, or a request pipeline highlighting the CSRF
gate.

---

## Slide 10 — Testing and evidence

**76 tests, 76 passing, exit code 0**

| Suite | Tests |
|-------|-------|
| Security and utilities | 11 |
| Accounts | 3 |
| Posts and reactions | 8 |
| Feeds, search, trending | 5 |
| Social graph and notifications | 5 |
| Persistence and rate limiting | 7 |
| HTTP integration and CSRF | 8 |
| Media, discovery and auth styling | 29 |

- Custom runner, no JUnit; assertions include `assertThrows`, `assertContains`.
- HTTP tests use a real `HttpServer` on an ephemeral port with cookies and CSRF.
- Media tests generate tiny MP4/image fixtures and check ranges and rejections.
- Persistence tests reload from disk rather than using mocks.
- Live curl walkthrough covered every required route, including uploads and ranges.

**Speaker note:** "The suite found two real defects: a Windows/OneDrive
atomic-move failure and an escaped apostrophe being linkified as a hashtag. Both
fixes are documented in the test report."

**Visual:** test summary block and a small pass/fail chart.

---

## Slide 11 — Challenges and lessons

1. **Atomic writes are a platform contract.** OneDrive rejected `ATOMIC_MOVE`;
   the fallback is a same-directory replace rename.
2. **Order matters for XSS.** Escaping before linkifying turns safety into a
   property of the pipeline.
3. **Session rotation and CSRF are coupled.** Login changes the token, so the new
   session must carry the flash.
4. **Deterministic ordering needs a tiebreaker.** An `AtomicLong` prevents
   same-millisecond ties.
5. **Pagination must run after filtering.** Deleted repost wrappers must not
   consume page slots.
6. **Test isolation is cheaper than debugging.** Temp directories and port 0.
7. **Escaping creates syntax too.** The linkifier must skip HTML entities such
   as `&#39;` or an apostrophe becomes a fake hashtag.

**Visual:** seven short cards, one per lesson.

---

## Slide 12 — Limitations, future work, conclusion

**Limitations**

- Single process, in-memory sessions, whole-file saves.
- Local-disk media without transcoding, thumbnails, CDN or virus scanning.
- No DMs, federation, password reset, 2FA or moderation tools.
- HTTP only in the demo; TLS is a deployment concern.

**Future work**

- Repository abstraction with SQLite/PostgreSQL.
- Media hardening, live updates, account recovery, moderation, observability.
- Accessibility audit, load testing, container deployment behind TLS.

**Conclusion**

> A complete, secure, tested microblogging platform can be built with the Java
> standard library alone. Constraints made the design clearer, not smaller.

**Closing line:** "Thank you — I'm happy to take questions."

**Visual:** one-line conclusion plus the project URL and demo credentials.

---

## Appendix A — Two-minute lightning demo

Use this if the slot is short.

1. **0:00** Open home feed logged out. "Public timeline, no JS."
2. **0:15** Log in as `demo`; show badge.
3. **0:30** Post `Hello #java @alice`.
4. **0:45** Click the tag and mention; like and reply.
5. **1:05** Open `/u/alice`; follow.
6. **1:20** Open notifications; mark read.
7. **1:35** Paste `<script>alert(1)</script>`; show escaped text.
8. **1:50** Show `/health` → `OK`; stop.

---

## Appendix B — Likely audience questions

Full answers are in [`viva-questions.md`](viva-questions.md). Short versions:

- **Why no framework?** The brief requires JDK-only; it also exposes routing,
  sessions, CSRF, hashing and persistence that frameworks hide.
- **Why TSV?** No JSON library is allowed, TSV is diffable, and the escaping
  contract is tiny.
- **Is it production-ready?** No. It is a correct single-node demo; the report
  lists the hardening steps.
- **What was hardest?** Cross-platform atomic file replacement and keeping
  session rotation consistent with CSRF.
- **What would you change first?** Move persistence behind an interface with a
  transactional database and raise PBKDF2 iterations.

---

## Appendix C — Slide production checklist

- [ ] Render Mermaid diagrams from `design.md` at readable resolution.
- [ ] Capture screenshots at 1440 px and 390 px widths.
- [ ] Keep code snippets to five lines or fewer.
- [ ] Rehearse the demo against a freshly seeded `data/` directory.
- [ ] Prepare an offline fallback (screenshots + test report).
- [ ] Check the projector colour profile; the UI uses soft purple/teal accents.
- [ ] Export slides to PDF as a backup.
