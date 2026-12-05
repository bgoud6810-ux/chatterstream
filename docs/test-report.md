# Test Report

## 1. Environment and command

| Item | Value |
|------|-------|
| Date | 4 December 2026 |
| Operating system | Windows 11 (10.0, amd64) |
| Runtime used for the recorded run | Java 26.0.2 (HotSpot) |
| Compilation target | Java 17 (`javac --release 17`) |
| Compiler flags | `-encoding UTF-8 -Xlint:all` |
| Test framework | Custom `TestRunner` (no JUnit, no libraries) |
| Test command | `java -cp "out;test-out" com.chatterstream.ChatterStreamTests` |
| Data isolation | Each test gets a fresh temp directory; HTTP tests use ephemeral ports |
| Compiler warnings | None |
| Exit code | 0 |

The application and tests are written against Java 17 APIs. The local machine
has JDK 26, so verification used `--release 17` to guarantee Java 17
compatibility. `run.sh`, `run.bat` and the Dockerfile use the installed JDK 17+
toolchain directly.

## 2. Summary

```text
-----------------------------------------------------
TEST SUMMARY
  Tests run:    76
  Passed:       76
  Failed:       0
  Result:       PASS
-----------------------------------------------------
```

| Module | Tests | Passed | Failed |
|--------|-------|--------|--------|
| Security and utilities | 11 | 11 | 0 |
| Accounts | 3 | 3 | 0 |
| Posts and reactions | 8 | 8 | 0 |
| Feeds, search and trending | 5 | 5 | 0 |
| Social graph and notifications | 5 | 5 | 0 |
| Persistence and rate limiting | 7 | 7 | 0 |
| HTTP integration and CSRF | 8 | 8 | 0 |
| Media, discovery and auth styling | 29 | 29 | 0 |
| **Total** | **76** | **76** | **0** |

The suite exceeds the required minimum of 25 tests and covers every area named
in the brief: hashing, validation, registration/login, duplicates, 280 limit,
edit/delete permissions, like/follow toggles, feed ordering, pagination, hashtag
and mention parsing, escaping/XSS, CSRF, rate limiting, notifications, trending,
search, persistence save/load, MP4 signatures and durations, multipart uploads,
byte ranges, traversal, media deletion, image signatures, seed replacement,
explore, reels and the auth background.

## 3. Detailed test cases

All results below are from the recorded run whose summary appears above.

| ID | Module | Description | Input | Expected | Actual | Status |
|----|--------|-------------|-------|----------|--------|--------|
| T-01 | Security | Password hash uses random salt and verifies | `secret123` hashed twice | Different hashes/salts; correct password verifies | Assertions held | PASS |
| T-02 | Security | Wrong password and malformed salt fail safely | `wrong-horse`, salt `not base64!!` | Both return false, no exception | Assertions held | PASS |
| T-03 | Security | Username validity | `" Alice_1 "`, `ab`, `bad name`, 21 chars, empty | Valid trimmed; others rejected | Assertions held | PASS |
| T-04 | Security | Password minimum length | `12345`, `123456`, 129 chars | 5 and 129 rejected; 6 accepted | Assertions held | PASS |
| T-05 | Security | 280-character boundary | 280 `a`, 281 `a`, blank | 280 accepted; 281/blank rejected | Assertions held | PASS |
| T-06 | Security | Open-redirect validation | `/post/abc`, `https://evil`, `//evil`, `/\\evil`, CRLF | Only relative path accepted; rest → `/` | Assertions held | PASS |
| T-07 | Security | HTML escaping | `<script>alert("x") & 'y'</script>` | Tags/quotes/ampersand escaped; no `<script>` | Assertions held | PASS |
| T-08 | Security | Escape-then-linkify XSS safety | Script payload + `#java @alice` + e-mail | Script escaped; tag/mention links generated; e-mail untouched | Assertions held | PASS |
| T-09 | Security | Tag and mention parsing | Duplicates, `a@b.com`, `@ab` | `{java, security_1}`, `{alice_2, bob}`, no false positives | Assertions held | PASS |
| T-10 | Security | Relative time formatting | now−10 s, −90 s, −3 h, −2 d | `just now`, `1m`, `3h`, `2d` | Assertions held | PASS |
| T-11 | Accounts | Register and login with hashed password | `Alice_1` / `secret1`, login `alice_1` | Same user; stored hash ≠ plaintext; wrong password rejected | Assertions held | PASS |
| T-12 | Accounts | Duplicate username rejected | Register `Alice_1`, then `ALICE_1` | ValidationException containing "already taken" | Assertions held | PASS |
| T-13 | Accounts | Generic login failure | Unknown username | Message exactly `Invalid username or password.` | Assertions held | PASS |
| T-14 | Posts | Create stores author and trimmed content | `"  Hello Chatter  "` | Author set, content `Hello Chatter`, one post | Assertions held | PASS |
| T-15 | Posts | Reply sets parent and thread context | Root + reply | Reply `parentId` = root; thread size 2; reply-to = `alice` | Assertions held | PASS |
| T-16 | Posts | Edit own post | `Before` → `After` | Content updated, edited flag and timestamp set | Assertions held | PASS |
| T-17 | Posts | Edit another user's post | Bob edits Alice's post | ValidationException; content unchanged | Assertions held | PASS |
| T-18 | Posts | Delete cascades replies/reposts | Root + reply + repost, delete by root author | 3 removed; store empty | Assertions held | PASS |
| T-19 | Posts | Delete another user's post | Bob deletes Alice's post | ValidationException; post still present | Assertions held | PASS |
| T-20 | Posts | Like toggle | Bob likes then unlikes | Count 1/liked, then 0/not liked | Assertions held | PASS |
| T-21 | Posts | Like notification | Bob likes Alice's post | Alice has one LIKE notification, unread 1 | Assertions held | PASS |
| T-22 | Social | Follow toggle and notification | Alice follows/unfollows Bob | Both users' sets updated; Bob notified; count returns to 0 | Assertions held | PASS |
| T-23 | Feeds | Following feed filtering | Alice follows Bob; Bob and Carol post | Feed contains Bob's post only | Assertions held | PASS |
| T-24 | Feeds | Newest-first ordering | Two posts created in order | Second post appears first | Assertions held | PASS |
| T-25 | Feeds | Pagination | 12 posts, page 1, 2, 99 | 10/2 items; pages 2; out-of-range clamps to page 2 | Assertions held | PASS |
| T-26 | Feeds | Trending window and top tags | Two `#java`, one `#security`, one 25 h-old `#oldtag` | `java` first (2); old tag excluded | Assertions held | PASS |
| T-27 | Feeds | Search | `ali`, `hello`, `#java`, blank | User, post, hashtag found; blank returns empty | Assertions held | PASS |
| T-28 | Notifications | Reply/mention creation without duplicates | Reply mentions `@alice` (parent) and `@carol`; separate `@alice` post | Alice gets REPLY + MENTION (2); Carol 1; parent mention not duplicated | Assertions held | PASS |
| T-29 | Notifications | Mark all read | One unread reply notification | 1 changed; unread 0 | Assertions held | PASS |
| T-30 | Social | Bio update and limit | `"  Java and coffee  "`, 161 chars | Trimmed/stored; 161 rejected | Assertions held | PASS |
| T-31 | Posts | Repost rules | Bob reposts Alice; repeats; Alice self-reposts | Wrapper displays original/reposter; duplicate and self rejected | Assertions held | PASS |
| T-32 | Security | Rate limit 20/10 min | 20 posts, 21st, then reset | 21st rejects with "too fast"; after reset accepted | Assertions held | PASS |
| T-33 | Persistence | Users/follows reload | Register, bio, follow; new repository | Bio, following and follower sets restored | Assertions held | PASS |
| T-34 | Persistence | Posts/replies/likes reload | Root, reply, like; new repository | 2 posts, parent, like count/liker restored | Assertions held | PASS |
| T-35 | Persistence | Notifications reload | Like creates notification; new repository | LIKE notification, unread 1 restored | Assertions held | PASS |
| T-36 | Persistence | TSV escaping round-trip | Newline, tab, backslash, quotes, ampersand | Content identical after reload | Assertions held | PASS |
| T-37 | Persistence | No temporary files remain | Trigger saves then list data dir | Zero `.tmp-` files | Assertions held | PASS |
| T-38 | Persistence | Full container reload | Create account/post; new `AppServices` | Login and feed restore the same post | Assertions held | PASS |
| T-39 | HTTP | Health endpoint | `GET /health` | 200, body `OK`, text/plain, no cookie | Assertions held | PASS |
| T-40 | HTTP/CSRF | Missing CSRF token | `POST /register` with session cookie only | 403, "Security check failed", user not created | Assertions held | PASS |
| T-41 | HTTP | Registration with CSRF | GET form token then POST matching passwords | 303 → `/`; user created; home shows `@webuser` + Log out | Assertions held | PASS |
| T-42 | HTTP/Session | Login CSRF and rotation | Register user, GET login, POST credentials | 303; session cookie changes; home authenticated | Assertions held | PASS |
| T-43 | HTTP | Security headers, no JS | `GET /` | CSP `default-src 'none'`, DENY, nosniff; `<style>` present; no `<script` | Assertions held | PASS |
| T-44 | HTTP/XSS | Rendered post escapes script | Post `<script>alert('xss')</script> #java @alice` | No raw script; `&lt;script&gt;`; tag/mention links | Assertions held | PASS |
| T-45 | HTTP | External `next` rejected | Follow with `next=https://evil.example/steal` | 303 Location `/u/alice` | Assertions held | PASS |
| T-46 | HTTP | Friendly 404 | `GET /definitely-not-a-page` | 404 with "Page not found" and home link | Assertions held | PASS |
| T-47 | Security/rendering | Escaped entities stay literal | `escapeAndLinkify("this morning's market & more #coffee")` | `&#39;` and `&amp;` preserved; no `/tag/39`; `#coffee` still linked | Assertions held | PASS |
| T-48 | Media/unit | MP4 signature | `ftyp` fixture vs text and a 4-byte header | Valid accepted; text and short header rejected | Assertions held | PASS |
| T-49 | Media/unit | MP4 duration with trailing moov | `mvhd` fixture where `moov` follows `mdat`; broken fixture | 5250 ms read; broken returns -1 | Assertions held | PASS |
| T-50 | Media/unit | Store and delete video | Store a 3 s fixture, then delete | Safe UUID id, duration, file exists then removed | Assertions held | PASS |
| T-51 | Media/unit | Non-MP4 rejected | `storeVideo` on a text file | `ValidationException` | Assertions held | PASS |
| T-52 | Media/unit | Duration cap | 180000 ms fixture | Rejected (must be under 180 s) | Assertions held | PASS |
| T-53 | Media/unit | Size cap | File extended past 50 MB | Rejected with "50 MB" | Assertions held | PASS |
| T-54 | Media/unit | Range parsing | `bytes=10-19`, `90-`, `-5` on 100 bytes | Correct start, end and length | Assertions held | PASS |
| T-55 | Media/unit | Bad ranges | Invalid, multiple and unsatisfiable ranges | Empty results, no crash | Assertions held | PASS |
| T-56 | Media/security | Safe media ids | Traversal and unsafe names | Only UUID ids accepted; others return 404 | Assertions held | PASS |
| T-57 | Media/service | Video-only post | Empty text plus one video | Allowed and appears in reels | Assertions held | PASS |
| T-58 | Media/service | Delete removes file | Delete a video post | Stored MP4 removed | Assertions held | PASS |
| T-59 | Media/limit | Upload rate limit | Five uploads, then a sixth | Five allowed; sixth rejected | Assertions held | PASS |
| T-60 | Seed | Versioned replacement | Seed v2 with images and old user data | Old data cleared, images grouped, marker written | Assertions held | PASS |
| T-61 | Seed | Missing media fallback | Empty seed directory | Text seed succeeds with a notice | Assertions held | PASS |
| T-62 | HTTP/multipart | Video upload | Multipart MP4 with CSRF | 303, post stored, `/media/{id}` serves the bytes | Assertions held | PASS |
| T-63 | HTTP/range | Media 206 and 416 | Valid range and bad range | 206 with `Content-Range`; 416 for bad range | Assertions held | PASS |
| T-64 | HTTP/security | Unknown and traversal media | `/media/..%2f...`, unknown UUID | Friendly 404 | Assertions held | PASS |
| T-65 | HTTP/multipart | Image-only post | Multipart PNG with CSRF | Post created; `/img/{id}` serves `image/png` | Assertions held | PASS |
| T-66 | Media/unit | Image signatures | JPEG, PNG and WebP fixtures | Correct MIME type detected for each | Assertions held | PASS |
| T-67 | Media/unit | Image size and storage | Oversized image vs a real PNG | Oversized rejected; real image stored | Assertions held | PASS |
| T-68 | Media/validation | Maximum four photos | Five images in one post | Rejected and no files stored | Assertions held | PASS |
| T-69 | HTTP/validation | Non-MP4 upload | Text file sent as a video | 303 with "does not look like an MP4"; no post | Assertions held | PASS |
| T-70 | HTTP/CSRF | Upload without token | Multipart video with no `_csrf` | 403 | Assertions held | PASS |
| T-71 | HTTP/explore | Six sections and media | `GET /explore` | Trending, Reels, Photos, Tags, People, Latest + media links | Assertions held | PASS |
| T-72 | HTTP/reels | Five per page | `GET /reels` | Exactly five `<video>` elements and a page 2 link | Assertions held | PASS |
| T-73 | HTTP/profile | Videos filter | `GET /u/{name}/videos` | Text-only chats hidden | Assertions held | PASS |
| T-74 | HTTP/auth | Frosted auth background | `GET /login` and `/register` | `body class="auth-page"`, background URL and card | Assertions held | PASS |
| T-75 | HTTP/static | Background headers | `GET /static/login-bg.png` | 200, `image/png`, length, cache and nosniff | Assertions held | PASS |
| T-76 | HTTP/static | Missing background | Renderer with the file removed | Gradient fallback, no crash | Assertions held | PASS |

## 4. Live server verification (curl)

After the automated suite, the server was started with
`java -cp out com.chatterstream.Main 8091` and exercised with `curl.exe` using
cookie jars. The first start replaced the old Java-themed data because
`data/seed.version` was absent, imported all 18 bundled media files and served
the checks below. The table records real HTTP responses from that run.

| Check | Request | Result |
|-------|---------|--------|
| Health | `GET /health` | `200`, body `OK` |
| Home | `GET /` | `200`, feed + composer + sidebar |
| Register form | `GET /register` | `200`, CSRF hidden field present (43 chars) |
| Register | `POST /register` (`verifyuser`) + CSRF | `303` → `/`; account created |
| Login form | `GET /login` | `200` |
| Demo login | `POST /login` (`demo` / `demo123`) + CSRF | `303` → `/`; session cookie set |
| Create chat | `POST /post` with `#java @demo` + CSRF | `303` → `/`; chat visible |
| Like | `POST /post/{id}/like` + CSRF | `303`; liked state visible |
| Follow | `POST /u/bob/follow` + CSRF | `303` → `/u/bob`; "Unfollow" button shown |
| Profile | `GET /u/demo` | `200` |
| Own profile | `GET /u/verifyuser` | `200`, bio and repost banner visible |
| Thread | `GET /post/{id}` | `200`, edited content, `edited` marker, liked state |
| Search | `GET /search?q=demo` | `200`, "Results for …" |
| Tag | `GET /tag/java` | `200`, `<h1>#java</h1>` |
| Following | `GET /following` | `200` |
| Notifications | `GET /notifications` | `200`; mention notification; mark-read → `303`; "caught up" afterwards |
| Pagination | `GET /?page=2` | `200`, Previous link present |
| Edit | `POST /post/{id}/edit` + CSRF | `303`; thread shows new text + `edited` |
| Repost | `POST /post/{id}/repost` + CSRF | `303`; profile shows "Reposted by" |
| Bio | `POST /u/verifyuser/bio` + CSRF | `303`; new bio visible |
| CSRF absence | `POST /post` without `_csrf` | `403`, "Security check failed" page |
| Open redirect | Follow with `next=https://evil.example/phish` | `303`, Location `http://localhost:8080/u/alice` |
| Not found | `GET /nope` | `404`, friendly page |
| Security headers | `GET /` | CSP, `X-Frame-Options: DENY`, `nosniff`, `no-store` present |
| Seed replacement | First start with no `seed.version` | Marker written as `2`; 22 users, 151 chats, 18 managed media files |
| Explore | `GET /explore` | `200`; six section headings, 12 photo links and 6 video links |
| Reels | `GET /reels` | `200`; 5 videos, 6 duration badges, page 2 link |
| Auth pages | `GET /login`, `GET /register` | `200`, `body class="auth-page"` and background URL |
| Background | `GET /static/login-bg.png` | `200`, `image/png`, `Content-Length: 33300`, `Cache-Control: public, max-age=86400`, `nosniff` |
| Video upload | Multipart `clip-01.mp4` + CSRF | `303` → `/`; post stored with 10000 ms and 991017 bytes |
| Media full | `GET /media/{id}` | `200`, `video/mp4`, `Accept-Ranges: bytes`, `Content-Length: 991017` |
| Media range | `Range: bytes=100-199` | `206`, `Content-Range: bytes 100-199/991017`, exactly 100 bytes |
| Invalid upload | Text file sent as video | `303` + flash "That file does not look like an MP4 video."; no post |
| Oversized upload | 51 MB MP4-shaped file | `303` + flash "Videos must be 50 MB or smaller."; no post |
| Upload CSRF | Multipart video without `_csrf` | `403`, "Security check failed" |
| Image | `GET /img/{id}` | `200`, `image/png`, 46110 bytes |
| Photo page | `GET /photo/{id}` | `200` |
| Entity fix | `GET /reels` | `&#39;` preserved and zero `/tag/39` links |

## 5. Defect found and fixed during verification

The first live start failed while seeding because the project sits in a
OneDrive-synced Windows folder. `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`
threw `AccessDeniedException` when replacing an existing `users.tsv`. The
temporary file was complete, but the atomic replacement was refused by the file
system.

**Fix:** `FileStore.writeLines` now catches any `IOException` from the atomic
attempt and falls back to a same-directory `Files.move(..., REPLACE_EXISTING)`
rename, which still replaces the target as one operation. If both attempts fail,
the original failure is suppressed on the fallback exception and surfaced.

**Verification:** all 76 tests still passed, including T-38 (no temp files), and
the server was restarted from empty data, seeded successfully, served all live
checks, and was stopped cleanly.

A second defect appeared during the media live run. Seed captions contain
apostrophes such as `this morning's market`. After escaping, the entity `&#39;`
was scanned by the hashtag linkifier, which turned `#39` into a bogus
`/tag/39` link and split the word. The same risk applied to `&amp;`.

**Fix:** `HtmlEscaper` now matches HTML entities first and consumes them whole
before looking for `@` or `#`, so escaped characters stay literal while real
hashtags and mentions are still linked. T-47 covers the regression, and the
live `/reels` page now shows `morning&#39;s market` with no `/tag/39` links.

## 6. Raw summary excerpt

```text
PASS 01  Password hashing uses a random salt and verifies
...
PASS 47  An unknown page returns a friendly 404
PASS 48  MP4 signature accepts ftyp and rejects other files
...
PASS 76  A missing background falls back to the gradient without crashing

-----------------------------------------------------
TEST SUMMARY
  Tests run:    76
  Passed:       76
  Failed:       0
  Result:       PASS
-----------------------------------------------------
```

## 7. Assessment

All required behaviours are implemented and verified. Coverage is strongest at
the service layer, where business rules live, and at the HTTP boundary for the
security-critical paths (CSRF, sessions, XSS, redirects, headers). Media
coverage is deliberately end to end: signature sniffing, duration parsing,
multipart streaming, size and rate limits, byte ranges, traversal rejection,
file deletion and seeded media import are all exercised, not just mocked.
Persistence is tested through real reloads rather than mocks. The suite is
deterministic: temporary directories, ephemeral ports and fixed rate-limit
settings remove cross-test interference.

Known gaps in automated coverage (documented rather than hidden): CSS/layout is
not screenshot-tested, the Docker image was not built on this machine because
Docker is not installed, and the Windows atomic-write fallback is exercised by
the live run rather than a dedicated fault-injection test. Video playback was
verified through headers and byte ranges, not by decoding frames in a browser.
