# Viva Questions and Answers

Twenty-five questions an examiner is likely to ask, with concise answers that
point at the actual code. Each answer is short enough to say aloud, followed by a
"show" hint for the live defence.

---

### 1. Why did you build this without a framework?

The brief requires Java 17 and the JDK only, but it is also a good learning
constraint. A framework would hide routing, form parsing, session cookies, CSRF,
password hashing, HTML escaping and file persistence — the exact mechanisms this
project is meant to demonstrate. With the JDK, every boundary is explicit and
auditable.

**Show:** `Router.handle` for routing and `PasswordHasher` for crypto.

---

### 2. Walk me through a request from browser to response.

1. `Router.handle` adds security headers.
2. `/health` short-circuits without a session.
3. `SessionManager` reads or creates the `chatter_session` cookie.
4. Query and (for POST) form bodies are parsed with a 1 MiB body cap.
5. The logged-in user is rehydrated from the session.
6. Every POST is checked against the session CSRF token; failure renders 403
   before any handler runs.
7. The path is normalised and dispatched to a feature handler.
8. The handler calls a service, then renders HTML or sends a 303 redirect.
9. Exceptions map to friendly 400/401/403/404/500 pages.

**Show:** `Router.java` lines around `handle` and `dispatch`.

---

### 3. How are sessions stored and why?

`SessionManager` keeps a `ConcurrentHashMap` of random 256-bit tokens to
`Session` objects. The cookie is `HttpOnly`, `SameSite=Lax`, `Path=/`, with a
seven-day `Max-Age`. Sessions are intentionally in memory: the requirement says
so, it makes logout and rotation trivial, and it avoids persisting bearer tokens.
The trade-off is that a restart logs everyone out; users, posts and
notifications still survive because they are on disk.

**Show:** `SessionManager.COOKIE_NAME` and `writeCookie`.

---

### 4. How does login prevent session fixation?

Login does not reuse the anonymous session. `AuthHandler` calls
`SessionManager.login`, which removes the old token, generates a new one, copies
the user id and any flash message, and sets the new cookie. An attacker who knew
the pre-login token cannot use it after authentication.

**Show:** `SessionManager.login`.

---

### 5. How does CSRF protection work?

Each session has a random CSRF token rendered as a hidden `_csrf` field on every
form. The router parses the POST body and compares the submitted value with the
session token using `MessageDigest.isEqual`. Missing or wrong values get a 403
page. The check is central, so no handler can forget it.

**Show:** `CsrfProtection.isValid` and the POST branch in `Router.handle`.

---

### 6. Why check CSRF in the router instead of each handler?

Because security should not depend on developer discipline. A new handler added
later inherits protection automatically. It also guarantees the check happens
before business logic, so a forged request cannot create a post, follow someone
or change a bio even transiently.

---

### 7. How are passwords stored?

`PasswordHasher` generates a 16-byte salt with `SecureRandom`, derives a 256-bit
key using PBKDF2WithHmacSHA256 with 60,000 iterations, and stores Base64 hash and
salt in separate TSV fields. Verification re-derives the key and compares with
`MessageDigest.isEqual`. Plaintext passwords are never written or logged.

**Show:** `PasswordHasher` and a line from `data/users.tsv`.

---

### 8. Is 60,000 PBKDF2 iterations enough?

It is a reasonable classroom value and far better than a plain hash, but it is
modest by current production guidance. The design stores salt and hash per user,
so raising the iteration count is straightforward; a production system should
also store an algorithm/version prefix so old hashes can be upgraded on next
login (or use Argon2/bcrypt via a dedicated library).

---

### 9. How do you prevent stored XSS?

All user text goes through `HtmlEscaper.escape` for `& < > " '`. Post bodies use
`escapeAndLinkify`, which escapes first and only then wraps hashtags and mentions.
Generated links contain only `[A-Za-z0-9_]`, so the markup cannot be broken out
of. The CSP also sets `default-src 'none'`, and the renderer has no raw-HTML
escape hatch for user content.

**Show:** post a `<script>` payload and inspect the escaped output.

---

### 10. Why escape before linkifying rather than the other way round?

If you linkify first, you create anchor markup and then have to escape around it
without destroying your own tags — a fragile, review-dependent process. Escaping
first means the dangerous characters are gone before any markup is generated.
The only thing inserted afterwards is a fixed anchor whose text and href come
from a restricted alphabet. Safety becomes a property of the pipeline, not of a
careful reviewer.

---

### 11. How do you avoid treating an e-mail address as a mention?

The regexes use a negative lookbehind for a word character:
`(?<![A-Za-z0-9_])@([A-Za-z0-9_]{3,20})`. In `name@example.com`, the `@` is
preceded by `e`, so it is not a mention. The same rule applies to hashtags, and
mention length must match the username rules (3–20).

**Show:** `HashtagParser` and the related unit test.

---

### 12. How are redirects kept on-site?

`Validator.safeRedirect` accepts only a path that starts with a single `/` and
rejects `//host`, backslashes, schemes (`://`), CR/LF and blank values; anything
else falls back to `/`. Every handler passes its `next` value through it. The
HTTP test submits `next=https://evil.example/steal` and asserts the Location is
`/u/alice`.

**Show:** the test case and a live attempt.

---

### 13. Why TSV instead of JSON or a database?

No JSON library is allowed, and a hand-written JSON parser/serialiser would add
code and bugs without teaching anything new. TSV is one record per line,
human-readable and diffable. The escaping contract is tiny: backslash, tab,
newline and carriage return. A database would be the right production answer, but
it is outside the JDK-only constraint.

---

### 14. How is data written safely?

Repositories serialise a snapshot while holding their lock, write it to a sibling
`.tmp-<uuid>` file with `CREATE_NEW`, then move it over the target. The first
attempt uses `ATOMIC_MOVE`; if the file system refuses (OneDrive on Windows did),
a same-directory `REPLACE_EXISTING` rename is used. A reader sees either the old
complete file or the new complete file, and the temp file is deleted in a
`finally` block.

**Show:** `FileStore.writeLines` and the "no temp files" test.

---

### 15. What happens if the process crashes between saving two files?

The three files are saved independently, so cross-file consistency is not
transactional. A crash can leave, for example, a post that references a user
already saved, but never a half-written line. This is documented as a known
limitation; a production design would use a write-ahead log or a database
transaction.

---

### 16. How do you handle concurrency?

The HTTP server uses a fixed thread pool of `max(4, CPUs × 2)`. Repository
mutating and reading methods are `synchronized`, so a snapshot cannot interleave
with another mutation. Likes and follows use concurrent sets for safe iteration.
The session map is concurrent, and the rate limiter is synchronized. Locks are
not held across repositories, which avoids lock-order inversion.

---

### 17. How does feed ordering and pagination work?

`FeedService` filters unrenderable posts (for example a repost whose original was
deleted), sorts by creation time descending with an id tiebreaker, computes the
total pages at 10 items per page, clamps the requested page into range, and
slices only the current page. Clamping means `?page=999` returns the last page
instead of an error.

**Show:** `FeedService.PAGE_SIZE` and a page-2 request.

---

### 18. Why model a repost as a wrapper post?

A wrapper stores `repostOfId` and displays the original author and content. This
preserves the original's likes and replies, keeps authorship honest, and gives a
natural "Reposted by @user" banner. Copying the text would duplicate content and
fragment counts; a join table would work but complicates feed ordering.

---

### 19. What does deleting a post actually remove?

`PostRepository.deleteCascade` removes the target, all nested replies, and every
repost wrapper pointing at any removed post. The service checks ownership first,
so only the author can trigger it. This keeps threads coherent and avoids
dangling links.

---

### 20. How do notifications avoid self-notifications and duplicates?

`NotificationService.notify` returns early when recipient equals actor. In
`PostService`, mention notifications are suppressed for the parent author because
that user already receives a REPLY notification. The notification repository
stores one record per event; the service builds the recipient set before
inserting. Tests cover reply-plus-mention and separate mention cases.

---

### 21. How does trending work?

`TrendingService` scans posts created in the last 24 hours, extracts hashtags with
`HashtagParser`, counts occurrences case-insensitively, and returns the top five.
It is computed on read from the in-memory posts, so there is no counter to drift
or rebuild.

---

### 22. How does search work and what are its limits?

`SearchService` does case-insensitive substring matching over usernames, bios,
post content and hashtags, returning capped sections (10 people, 20 chats,
20 tags). It is simple and predictable but not ranked or tokenised; a production
system would use an index.

---

### 23. How is rate limiting implemented?

`RateLimiter` keeps a deque of timestamps per user. On each attempt it removes
entries older than ten minutes; if 20 remain, it rejects. `PostService` applies it
to posts and reposts and surfaces a friendly flash rather than an exception page.
The window is per user, as required; per-IP limiting is listed as future work.

---

### 24. How does the test suite work without JUnit?

`TestRunner` is a small custom harness: `test(name, Runnable)` catches assertion
errors, records pass/fail, prints a numbered line, and `summary()` returns the
failure count. `ChatterStreamTests` runs five suites and exits non-zero on
failure, so scripts and Docker stop. Assertions cover equality, contains,
not-contains, true/false and expected exceptions. Media tests build tiny MP4 and
image fixtures in memory, so no binary test assets are required.

**Show:** a failing assertion's output and the final summary.

---

### 25. What are the main limitations and what would you do next?

Limitations: single process, in-memory sessions, whole-file saves, local-disk
media with no transcoding or thumbnails, DMs, federation, password reset, 2FA or
moderation, and HTTP-only in the demo. Next steps: put repositories behind
interfaces and add SQLite/PostgreSQL with transactions; move media to object
storage with a CDN and background transcoding; add TLS and `Secure` cookies;
raise PBKDF2 iterations or move to Argon2; add login throttling/2FA; add
moderation and observability; and add concurrency/fault-injection tests for the
persistence layer.

**Show:** the limitations section of `project-report.md`.

---

### 26. How does video upload and streaming work?

`POST /post` is parsed as `multipart/form-data` by a streaming parser. Fields are
capped at 1 MiB; file parts are written straight to a temp file, so a 50 MB
upload never sits in memory. `MediaStore.storeVideo` checks the 50 MB cap, reads
the first box to require `ftyp`, then walks the box tree to find `moov/mvhd` for
the duration. The walker supports 64-bit sizes and a `moov` box placed after the
media data (common in files written by some encoders). Files under 180 s get a
random UUID name under `data/media/`. `GET /media/{id}` re-validates the UUID and
implements single-range HTTP: `Accept-Ranges: bytes`, `206` with `Content-Range`
and exact `Content-Length`, or `416` for an unsatisfiable range. That is what
lets the native `<video>` element seek without JavaScript.

**Show:** `Mp4Validator`, `MediaStore.storeVideo`, `MediaHandler`.

---

### 27. How do photos and the Explore page work?

Photos use the same multipart path. `ImageValidator` sniffs JPEG (`FF D8 FF`),
PNG (`89 50 4E 47`) and WebP (`RIFF....WEBP`) signatures; the file extension is
ignored. At most four images of 8 MB each are accepted, each stored under a
random UUID in `data/media/images/`. The feed renders a responsive lazy grid and
each image links to `/photo/{id}`, which shows the photo with its chat context.
`/explore` is assembled from existing services: trending tags, the newest reels,
recent photos, curated hashtag groups, suggested people and the latest chats.

**Show:** `ImageValidator`, `DiscoverHandler`, `PhotoHandler`, the `/explore`
template in `HtmlRenderer`.

---

## Bonus questions

### Why did the first live start fail, and what did you change?

The project sits in a OneDrive-synced Windows folder. `Files.move` with
`ATOMIC_MOVE` and `REPLACE_EXISTING` threw `AccessDeniedException` when replacing
an existing `users.tsv`, even though the temp file was complete. `FileStore` now
catches any `IOException` from the atomic attempt and falls back to a
same-directory `REPLACE_EXISTING` rename, which still replaces the target in one
operation. All 76 tests still pass, including the no-temp-files test.

### Why did an apostrophe become a hashtag link, and how was it fixed?

Post bodies are escaped before linkification. That turned `morning's` into
`morning&#39;s`, and the hashtag pattern saw `#39` inside the entity and wrapped
it in `/tag/39`. The fix is to match HTML entities first and consume them whole;
only text outside entities is scanned for `@` and `#`. A regression test covers
`&#39;`, `&amp;` and a real `#coffee` tag in the same string.

### Why does the page have no JavaScript?

The brief forbids it, and the application does not need it: forms submit, links
navigate, CSS handles layout and hover/focus states. Validation is server-side,
which is the only trustworthy place anyway. The cost is no live character
counter or inline confirmation; the benefit is a small, accessible, testable
surface.

### What happens if two users post in the same millisecond?

`PostService` uses an `AtomicLong` that returns `max(now, previous + 1)`, so every
post gets a strictly increasing timestamp. Feed sorting also uses the post id as
a tiebreaker. This keeps ordering deterministic in tests and in production.

### Why is the session cookie not marked `Secure`?

Because the demo runs over plain HTTP on localhost. A `Secure` cookie would not be
sent, and login would silently fail. In production the app should sit behind TLS
and add `Secure`; this is called out in the limitations and hardening sections.

### How do you know the rendered page is safe if the tests pass?

Tests cover the important paths (escaping, linkification, CSRF, headers), but the
stronger argument is structural: every user string goes through `escape`, there is
no raw-HTML API in the renderer, generated links use a restricted alphabet, and
the CSP blocks scripts. Tests are evidence; the construction is the guarantee.
