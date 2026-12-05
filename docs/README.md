# Chatter Stream — Documentation

This folder contains the complete written submission for **Chatter Stream: A
Lightweight Microblogging Platform**, built with Java 17 and the JDK only.

## Read in this order

| # | Document | What it covers | Audience |
|---|----------|----------------|----------|
| 1 | [problem-statement.md](problem-statement.md) | Background, problem, objectives, scope, personas, success criteria | Everyone |
| 2 | [requirements.md](requirements.md) | Functional and non-functional requirements, constraints, assumptions, traceability | Everyone |
| 3 | [design.md](design.md) | Layered architecture, ER model, class diagram, create-post and login sequences, use-case diagram, design decisions, data format, concurrency and security design | Developers, examiners |
| 4 | [test-report.md](test-report.md) | Real test environment, 76 case results, live curl verification, defects found and fixed | Evaluators |
| 5 | [user-manual.md](user-manual.md) | Step-by-step usage for every feature, errors, troubleshooting | End users |
| 6 | [project-report.md](project-report.md) | Full PBL report: abstract, literature, methodology, implementation, results, security analysis, challenges, limitations, future scope, references | Evaluators |
| 7 | [presentation-outline.md](presentation-outline.md) | Twelve-slide outline, two-minute demo script, production checklist | Presenters |
| 8 | [viva-questions.md](viva-questions.md) | Twenty-seven likely questions with concise, code-anchored answers | Presenters |

## Project at a glance

- **Runtime:** Java 17+, `com.sun.net.httpserver.HttpServer`, `java.nio.file`,
  `javax.crypto`.
- **UI:** server-rendered HTML and embedded CSS; no JavaScript, no external
  assets.
- **Features:** accounts, 280-character chats, threads, likes, reposts, follows,
  profiles, bios, hashtags, mentions, trending, search, notifications with an
  unread badge, paginated feeds, MP4 video posts, photo sets, reels, Explore and
  a styled auth screen.
- **Security:** PBKDF2WithHmacSHA256 + random salt, constant-time comparisons,
  HttpOnly/SameSite sessions, per-session CSRF on every POST, escape-first
  rendering, CSP and defensive headers, relative-only redirects, posting and
  upload rate limits, signature-checked media.
- **Persistence:** thread-safe in-memory repositories saved to escaped TSV files
  with atomic temp-file replacement and startup reload; media lives under
  `data/media/`.
- **Verification:** 76/76 automated tests pass with a custom runner; every
  required route was also checked against a live server.

## Quick links for an evaluator

```bash
# From the project root
./run.sh            # Linux/macOS/Git Bash: compile, test, run
run.bat             # Windows: compile, test, run
```

Then open **http://localhost:8080** and log in with:

| Username | Password |
|----------|----------|
| `demo` | `demo123` |
| `alice` | `alice123` |
| `bob` | `bob123` |
| other seeded users | `password123` |

Try these routes:

- `/` — global feed and composer with media uploads
- `/following` — following feed
- `/explore` — six-section discovery page
- `/reels` — scroll-snap video feed
- `/u/demo` — profile with a Videos tab
- `/login` — frosted auth card over the bundled background
- `/tag/java` — hashtag feed
- `/search?q=security` — people, chats and tags
- `/notifications` — notification centre
- `/health` — plain-text `OK`

## Evidence map

| Claim | Evidence |
|-------|----------|
| All features work | `test-report.md` section 3 and 4; `user-manual.md` |
| 76/76 tests pass | `test-report.md` section 2 and 6; run `run.sh`/`run.bat` |
| CSRF, XSS, redirects are covered | `test-report.md` T-41–T-47; `design.md` section 10 |
| Uploads and ranges are covered | `test-report.md` T-48–T-76; `design.md` section 1.3 |
| Data survives restart | `test-report.md` T-34–T-39; `design.md` section 8 |
| Architecture is layered | `design.md` sections 1–3 |
| Deployment is reproducible | root `README.md`; `Dockerfile`; `run.sh`; `run.bat` |

## Screenshots

Screenshot files are referenced as `screenshots/<name>.png` and are the only
placeholders in the documentation:

- `home-feed.png` — global feed, composer and sidebar
- `thread.png` — conversation and replies
- `profile.png` — profile, statistics, video tab and bio editor
- `reels.png` — scroll-snap video player
- `explore.png` — discovery sections and photo grid
- `login.png` — frosted auth card on the bundled background
- `notifications.png` — unread notifications
- `search.png` — people, chats and hashtags
- `mobile.png` — responsive layout

## Documentation conventions

- Diagrams use [Mermaid](https://mermaid.js.org/) and render on GitHub or any
  Mermaid-capable Markdown viewer.
- Test identifiers (`T-01` … `T-76`) match between `test-report.md` and
  `requirements.md`.
- Commands are shown for PowerShell/Windows where they differ from Unix.
- All results quoted in the test report are from the recorded run described in
  its environment table, not estimates.
