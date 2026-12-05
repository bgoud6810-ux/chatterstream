# System Design

## 1. Architecture overview

Chatter Stream is a **server-rendered, layered monolith**. A browser sends a
cookie-bearing HTTP request; a single `Router` performs session resolution and
CSRF enforcement, then delegates to a feature handler. Handlers call services.
Services enforce business rules, coordinate repositories and utilities, and
return model objects or view records. Repositories own thread safety and
persistence. Only the web layer knows about HTML.

The design deliberately keeps dependencies pointing inward:

```text
web  →  service  →  repository  →  model
          ↓             ↓
        util        util / data files
```

Handlers never import repositories. Services never import `com.sun.net.httpserver`
or HTML classes. Models have no knowledge of storage or HTTP.

### 1.1 Layered architecture

```mermaid
flowchart TB
    Browser["Browser<br/>HTML forms + links, no JavaScript"]

    subgraph Web["Web layer (com.chatterstream.web)"]
        Router["Router<br/>routing · sessions · CSRF · errors"]
        Handlers["Feature handlers<br/>Home · Auth · Post · Profile<br/>Search · Tag · Notification · Health"]
        Renderer["HtmlRenderer<br/>layout · cards · CSS"]
        Support["SessionManager · CsrfProtection<br/>FormParser · RequestContext"]
        Router --> Handlers
        Handlers --> Renderer
        Router --> Support
    end

    subgraph Service["Service layer (com.chatterstream.service)"]
        Auth["AuthService"]
        PostSvc["PostService"]
        Feed["FeedService"]
        Notif["NotificationService"]
        Search["SearchService"]
        Trend["TrendingService"]
        Limit["RateLimiter"]
        Demo["DemoDataSeeder"]
    end

    subgraph Repo["Repository layer (com.chatterstream.repository)"]
        UserRepo["UserRepository"]
        PostRepo["PostRepository"]
        NotifRepo["NotificationRepository"]
    end

    subgraph Domain["Domain + utilities"]
        Models["User · Post · Notification"]
        Utils["PasswordHasher · HtmlEscaper · Validator<br/>HashtagParser · TimeFormatter · Tsv · FileStore"]
    end

    Disk[("data/users.tsv<br/>data/posts.tsv<br/>data/notifications.tsv")]

    Browser -->|"HTTP :8080"| Router
    Handlers --> Auth & PostSvc & Feed & Notif & Search & Trend
    Auth & PostSvc & Feed & Notif & Search & Trend --> UserRepo & PostRepo & NotifRepo
    UserRepo & PostRepo & NotifRepo --> Models
    Repo --> Disk
    Service --> Utils
    Renderer --> Utils
```

### 1.2 Request lifecycle

1. `Router.handle` applies security headers.
2. `/health` short-circuits without creating a session.
3. `SessionManager` reads the `chatter_session` cookie or creates an anonymous
   session and sets one.
4. Query and (for POST) form bodies are parsed with size limits.
5. The current user is rehydrated from the session id.
6. **Every POST** is checked against the session CSRF token; failure returns
   403 before any handler or service executes.
7. `Router` normalises the path and dispatches to a handler.
8. The handler calls a service, builds a flash message if needed, and either
   renders HTML or sends a 303 redirect (POST/Redirect/GET).
9. Exceptions are mapped to friendly 400/401/403/404/500 pages; no stack trace
   is written to the response.

---

### 1.3 Media, multipart and static assets

Media support is an additive layer; the existing web -> service -> repository
direction is unchanged:

```text
POST /post (multipart/form-data)
  Router
    -> MultipartParser (streams fields and file parts to data/media/tmp)
    -> PostHandler
        -> MediaStore.storeVideo / storeImage
            -> Mp4Validator / ImageValidator / ByteRange
        -> PostService.createWithMedia
    -> PostRepository.save (12-column TSV)

GET /media/{id}  -> MediaHandler -> MediaStore.videoFile -> ByteRange -> 200/206/416
GET /img/{id}    -> MediaHandler -> MediaStore.imageFile -> sniffed MIME type
GET /photo/{id}  -> PhotoHandler -> PostRepository.findByImageId + FeedService
GET /static/*    -> MediaHandler -> StaticAssets whitelist (login-bg.png only)
```

Key invariants:

- The request body is never buffered whole. Text fields are capped at 1 MiB and
  file parts are written directly to temporary files.
- Uploaded names are discarded. `MediaStore` generates UUID names and
  `safeId` re-validates every read, so traversal cannot reach `data/*.tsv`.
- Signature and size checks happen before a file is moved into `data/media`.
- Video duration is read from `moov/mvhd`; the walker supports 64-bit box sizes,
  boxes extending to end-of-file and a `moov` box after `mdat`.
- `GET /media/{id}` implements single-range HTTP semantics for HTML5 players.
- The auth background is served only from the fixed whitelist
  `/static/login-bg.png` (alias `/static/background.png`). If the file is absent
  the page still renders its CSS gradient.

#### Seeding and versioning

`DemoDataSeeder.SEED_VERSION` is stored in `data/seed.version`. If the marker is
missing or older than the code, or the user store is empty, the seeder clears
posts, users, notifications and managed media, then rebuilds the 22-user demo
community. The second start is a no-op. Optional clips come from `seed-media/`
and images from `seed-media/images/`; each is validated and copied into managed
storage. Missing or broken files are skipped with a printed notice, never a
startup failure.

## 2. Entity-relationship model

`Follow` and `Like` are conceptual join entities. In the implementation they are
stored as id sets (`User.following`, `User.followers`, `Post.likedBy`) to keep
lookups O(1) and persistence compact; the relationships are identical.

```mermaid
erDiagram
    USER {
        string id PK
        string username UK
        string passwordHash
        string salt
        string bio
        long createdAt
    }
    POST {
        string id PK
        string authorId FK
        string content
        long createdAt
        long editedAt
        string parentId FK
        string repostOfId FK
        string videoId
        long videoDurationMs
        long videoSizeBytes
        string imageIds
    }
    FOLLOW {
        string followerId FK
        string followedId FK
        long createdAt
    }
    LIKE {
        string userId FK
        string postId FK
        long createdAt
    }
    NOTIFICATION {
        string id PK
        string recipientId FK
        string actorId FK
        string type
        string postId FK
        long createdAt
        boolean read
    }

    USER ||--o{ POST : authors
    USER ||--o{ FOLLOW : "follower"
    USER ||--o{ FOLLOW : "followed"
    USER ||--o{ LIKE : gives
    POST ||--o{ LIKE : receives
    USER ||--o{ NOTIFICATION : receives
    USER ||--o{ NOTIFICATION : triggers
    POST ||--o{ POST : "reply (parentId)"
    POST ||--o{ POST : "repost (repostOfId)"
```

### 2.1 Model invariants

- Usernames are unique case-insensitively; ids are UUID strings.
- A post is either a normal post (`parentId = null`, `repostOfId = null`), a
  reply (one parent), or a repost wrapper (`repostOfId` points to a normal post,
  content is empty). Reposts cannot be replied to or edited; the UI targets the
  original.
- Likes live on the original post, so repost wrappers do not fragment counts.
- Deleting a post removes its direct and nested replies and every repost wrapper
  of each removed post.
- Notifications always have an actor; the recipient never equals the actor.
- A follow edge is stored on both users; repository operations keep both sides
  consistent in one synchronized call.

---

## 3. Class diagram

```mermaid
classDiagram
    class Main {
        +main(String[] args)
        -resolvePort(String[]) int
        -printBanner(int)
        -lanAddress() String
        -openBrowser(int)
    }

    class AppServices {
        +AuthService auth
        +PostService postService
        +FeedService feeds
        +NotificationService notificationService
        +SearchService search
        +TrendingService trending
        +create(Path) AppServices
    }

    class Router {
        -AppServices services
        -SessionManager sessions
        +handle(HttpExchange)
        -dispatchGet(RequestContext, String)
        -dispatchPost(RequestContext, String)
    }

    class Handler {
        <<interface>>
        +handle(RequestContext)
    }

    class HomeHandler
    class AuthHandler
    class PostHandler
    class ProfileHandler
    class SearchHandler
    class TagHandler
    class NotificationHandler
    class HealthHandler
    class DiscoverHandler
    class PhotoHandler
    class MediaHandler

    class HtmlRenderer {
        +page(...)
        +home(...)
        +thread(...)
        +profile(...)
        +search(...)
        +tag(...)
        +notifications(...)
        +error(...)
    }

    class SessionManager {
        +getOrCreate(HttpExchange) Session
        +login(HttpExchange, Session, String) Session
        +logout(HttpExchange, Session)
    }
    class CsrfProtection {
        +isValid(Session, String) boolean
    }
    class FormParser {
        +parseQuery(String) Map
        +parseBody(HttpExchange) Map
    }
    class RequestContext {
        +currentUser() User
        +csrfField() String
        +redirect(String)
        +html(int, String)
    }

    class Mp4Validator {
        +hasFtyp(Path) boolean
        +durationMillis(Path) long
    }
    class ImageValidator {
        +sniff(Path) String
    }
    class ByteRange {
        +parse(String, long) Optional
        +start() long
        +end() long
    }
    class MediaStore {
        +storeVideo(Path) StoredVideo
        +storeImage(Path) StoredImage
        +deleteVideo(String)
        +deleteImage(String)
    }
    class MultipartParser {
        +parse(HttpExchange) Result
    }
    class StaticAssets {
        +resolve(String) Path
    }

    class AuthService {
        +register(String, String, String) User
        +login(String, String) User
        +updateBio(String, String) User
        +toggleFollow(String, String) boolean
    }
    class PostService {
        +create(String, String, String) Post
        +edit(String, String, String) Post
        +delete(String, String) int
        +toggleLike(String, String) boolean
        +repost(String, String) Post
    }
    class FeedService {
        +global(int, String) FeedPage
        +following(String, int) FeedPage
        +profile(String, int, String) Optional~FeedPage~
        +tag(String, int, String) FeedPage
        +thread(String, String) List~FeedItem~
        +suggestUsers(String, int) List~User~
    }
    class NotificationService {
        +notify(String, String, Type, String)
        +list(String) List~NotificationView~
        +unreadCount(String) int
        +markAllRead(String) int
    }
    class SearchService {
        +search(String, String) SearchResults
    }
    class TrendingService {
        +topTags(int) List~TagCount~
    }
    class RateLimiter {
        +tryAcquire(String) boolean
        +reset(String)
    }

    class UserRepository {
        +add(User) boolean
        +findById(String) Optional~User~
        +findByUsername(String) Optional~User~
        +follow(String, String) boolean
        +unfollow(String, String) boolean
        +updateBio(String, String) boolean
    }
    class PostRepository {
        +add(Post)
        +findById(String) Optional~Post~
        +toggleLike(String, String) boolean
        +edit(String, String, long) boolean
        +deleteCascade(String) int
    }
    class NotificationRepository {
        +add(Notification)
        +forRecipient(String, int) List~Notification~
        +unreadCount(String) int
        +markAllRead(String) int
    }

    class User {
        -String id
        -String username
        -String passwordHash
        -String salt
        -String bio
        -Set~String~ following
        -Set~String~ followers
    }
    class Post {
        -String id
        -String authorId
        -String content
        -long createdAt
        -long editedAt
        -String parentId
        -String repostOfId
        -Set~String~ likedBy
        -String videoId
        -long videoDurationMs
        -long videoSizeBytes
        -List~String~ imageIds
    }
    class Notification {
        -String id
        -String recipientId
        -String actorId
        -Type type
        -String postId
        -boolean read
    }

    Main --> AppServices
    Main --> Router
    Router --> Handler
    Router --> SessionManager
    Router --> HtmlRenderer
    Handler <|.. HomeHandler
    Handler <|.. AuthHandler
    Handler <|.. PostHandler
    Handler <|.. ProfileHandler
    Handler <|.. SearchHandler
    Handler <|.. TagHandler
    Handler <|.. NotificationHandler

    AuthHandler --> AuthService
    PostHandler --> PostService
    HomeHandler --> FeedService
    ProfileHandler --> AuthService
    ProfileHandler --> FeedService
    SearchHandler --> SearchService
    TagHandler --> FeedService
    NotificationHandler --> NotificationService

    AuthService --> UserRepository
    AuthService --> NotificationService
    PostService --> PostRepository
    PostService --> UserRepository
    PostService --> NotificationService
    PostService --> RateLimiter
    FeedService --> PostRepository
    FeedService --> UserRepository
    SearchService --> UserRepository
    SearchService --> PostRepository
    TrendingService --> PostRepository

    UserRepository --> User
    PostRepository --> Post
    NotificationRepository --> Notification
```

---

## 4. Sequence diagram: create a chat

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant B as Browser
    participant R as Router
    participant SM as SessionManager
    participant PH as PostHandler
    participant PS as PostService
    participant V as Validator
    participant RL as RateLimiter
    participant PR as PostRepository
    participant NP as HashtagParser
    participant NS as NotificationService
    participant NR as NotificationRepository
    participant FS as FileStore

    U->>B: Write text and submit form
    B->>R: POST /post (cookie + _csrf)
    R->>SM: getOrCreate(exchange)
    SM-->>R: session
    R->>R: parse form, load current user
    alt CSRF missing or wrong
        R-->>B: 403 friendly error page
    else CSRF valid
        R->>PH: create(ctx)
        PH->>PS: create(userId, content, parentId)
        PS->>V: requirePostContent(content)
        alt blank or >280 chars
            V-->>PS: ValidationException
            PS-->>PH: ValidationException
            PH-->>B: 303 redirect + error flash
        else valid
            PS->>RL: tryAcquire(userId)
            alt 21st post in 10 minutes
                RL-->>PS: false
                PS-->>PH: ValidationException "too fast"
                PH-->>B: 303 redirect + error flash
            else allowed
                PS->>PR: add(post)
                PR->>FS: writeLines(temp) then move
                FS-->>PR: atomic replace
                PR-->>PS: saved
                PS->>NP: extractMentions(content)
                PS->>NS: notify(reply / mention)
                NS->>NR: add(notification)
                NR->>FS: atomic save
                PS-->>PH: Post
                PH-->>B: 303 See Other (Location: /)
                B->>R: GET /
                R-->>B: 200 feed with new chat
            end
        end
    end
```

---

## 5. Sequence diagram: login

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant B as Browser
    participant R as Router
    participant AH as AuthHandler
    participant AS as AuthService
    participant UR as UserRepository
    participant PH as PasswordHasher
    participant SM as SessionManager
    participant DB as data/users.tsv

    U->>B: Enter username and password
    B->>R: GET /login
    R->>SM: getOrCreate(exchange)
    SM-->>R: anonymous session + Set-Cookie
    R-->>B: login form with _csrf
    U->>B: Submit credentials
    B->>R: POST /login (cookie + _csrf)
    R->>R: CSRF verification
    alt invalid token
        R-->>B: 403
    else valid token
        R->>AH: login(ctx)
        AH->>AS: login(username, password)
        AS->>UR: findByUsername(username)
        UR->>DB: (in-memory, loaded at startup)
        UR-->>AS: Optional<User>
        AS->>PH: verify(password, hash, salt)
        PH->>PH: PBKDF2 60k iterations + constant-time compare
        alt credentials correct
            PH-->>AS: true
            AS-->>AH: User
            AH->>SM: login(exchange, oldSession, userId)
            SM->>SM: remove anonymous token, create new token
            SM-->>B: Set-Cookie (new session) + 303 /
            B->>R: GET / with new cookie
            R-->>B: authenticated home feed
        else wrong username or password
            PH-->>AS: false
            AS-->>AH: AuthException("Invalid username or password.")
            AH-->>B: 401 login form with generic error
        end
    end
```

---

## 6. Use-case diagram

```mermaid
flowchart LR
    Visitor(("Visitor"))
    Member(("Member"))
    Owner(("Post owner"))

    subgraph CS["Chatter Stream"]
        Register([Register account])
        Login([Log in])
        Browse([Browse global feed])
        Search([Search users / chats / tags])
        ViewTag([View hashtag])
        ViewProfile([View profile])
        ViewThread([View thread])

        Post([Create chat])
        Reply([Reply])
        Like([Like / unlike])
        Repost([Repost])
        Edit([Edit own chat])
        Delete([Delete own chat])
        Follow([Follow / unfollow])
        Bio([Edit own bio])
        Trending([View trending])
        Notify([Read notifications])
        MarkRead([Mark all read])
        Health([Check /health])
    end

    Visitor --> Register
    Visitor --> Login
    Visitor --> Browse
    Visitor --> Search
    Visitor --> ViewTag
    Visitor --> ViewProfile
    Visitor --> ViewThread
    Visitor --> Health

    Member --> Post
    Member --> Reply
    Member --> Like
    Member --> Repost
    Member --> Follow
    Member --> Bio
    Member --> Notify
    Member --> MarkRead
    Member --> Trending
    Member --> ViewThread
    Member --> Search

    Owner --> Edit
    Owner --> Delete
```

---

## 7. Design decisions and rationale

| # | Decision | Alternatives considered | Why this choice |
|---|----------|-------------------------|-----------------|
| D-01 | JDK `HttpServer` + one `Router` | Spring Boot, Jetty, Javalin | Constraint is JDK-only; a single front controller makes routing, CSRF and error handling auditable |
| D-02 | Server-rendered HTML from text blocks | SPA + JSON API | No JavaScript allowed; forms/links are universally accessible and simple to test |
| D-03 | In-memory collections + TSV snapshots | Embedded DB, serialized Java objects | Meets "in memory, save to data" requirement; human-readable diffable files; no external dependency |
| D-04 | Escaped TSV rather than JSON | Hand-written JSON | No JSON library; tabs/newlines/backslashes have a tiny, documented escaping contract; one record per line |
| D-05 | Temp file + move after every change | Append-only log, periodic flush | Crash-safe complete snapshots; easy to reason about; datasets are small |
| D-06 | Same-directory rename fallback | Fail on unsupported file systems | Windows/OneDrive rejects `ATOMIC_MOVE` over an existing target; a same-directory rename still replaces atomically |
| D-07 | Layered services; handlers never touch repositories | Fat handlers | Enforces business rules in one place; every rule is unit-testable without HTTP |
| D-08 | PBKDF2WithHmacSHA256 + per-user salt | SHA-256, BCrypt (not in JDK) | Only JDK crypto allowed; PBKDF2 is standard, configurable and slow by design |
| D-09 | `MessageDigest.isEqual` for hashes and CSRF | `String.equals` | Constant-time comparison avoids timing side channels |
| D-10 | Synchronizer-token CSRF, checked in Router | Origin/Referer checks | Works without JS; centralised enforcement cannot be forgotten by a handler; 403 before business logic |
| D-11 | Session fixation rotation on login | Reuse anonymous token | Prevents an attacker who knows the pre-login token from hijacking the authenticated session |
| D-12 | Repost as a wrapper post | Copy original text | Preserves original author, likes and replies; feed ordering uses repost time; "Reposted by" is natural |
| D-13 | Like/reply counts computed on read | Denormalised counters | No drift or rebuild logic; dataset is small; indexes are in memory |
| D-14 | Cascade delete replies/reposts | Soft delete, orphan posts | Keeps threads coherent and avoids dangling links; simple predictable behaviour |
| D-15 | Fixed 10-item pages, clamped page numbers | Cursor pagination, infinite scroll | Requirement specifies 10 and `?page=N`; clamping avoids empty/invalid pages without errors |
| D-16 | In-memory sessions | Signed stateless cookies, persisted sessions | Requirement says in-memory store; simple rotation/logout; restart logs users out but data survives |
| D-17 | Seed only when `users.tsv` has no accounts | Always seed, CLI flag | First run is friendly; real data is never overwritten; deleting TSV files resets the demo |
| D-18 | Escape first, linkify second | Sanitise with regex, allow raw HTML | Regex sanitisers are hard to get right; escaping then wrapping a constrained alphabet is provably safe |
| D-19 | 20 posts / 10 min per user | Per-IP, token bucket | Requirement specifies per-user; sliding window is simple, accurate and easy to test |
| D-20 | Thread pool sized to CPU × 2 | Single-threaded executor | Demonstrates thread-safe repositories; handles concurrent browser assets and curl checks |

---

## 8. Data format

Every file starts with a comment header (`# ... v1`) and then one record per
line. Fields are tab-separated. The `Tsv` utility escapes:

| Raw | Stored |
|-----|--------|
| `\` | `\\` |
| tab | `\t` |
| newline | `\n` |
| carriage return | `\r` |

### users.tsv

```text
id  username  passwordHash  salt  bio  createdAt  followingIds  followerIds
```

`followingIds` and `followerIds` are comma-separated UUIDs (UUIDs never contain
commas). Password hashes and salts are Base64.

### posts.tsv

```text
id  authorId  content  createdAt  editedAt  parentId  repostOfId  likedByIds
videoId  videoDurationMs  videoSizeBytes  imageIds
```

The original 8-column form is still accepted on load. New rows use all 12
columns; `imageIds` is a comma-separated list of UUIDs. Media files are stored
outside the TSV in `data/media/` (videos) and `data/media/images/` (photos), so
a data backup should include the whole `data/` directory.

Empty `parentId`/`repostOfId` means absent. `editedAt = 0` means never edited.
`likedByIds` is comma-separated.

### notifications.tsv

```text
id  recipientId  actorId  type  postId  createdAt  read
```

`type` is one of `LIKE`, `REPLY`, `MENTION`, `FOLLOW`. `postId` is empty for
follows. `read` is `true`/`false`.

### Atomic write sequence

```text
1. create data/<name>.tsv.tmp-<uuid>
2. write all lines (UTF-8) and close
3. move temp over target:
   a. try ATOMIC_MOVE + REPLACE_EXISTING
   b. if the file system refuses, try same-directory REPLACE_EXISTING rename
4. delete temp if it still exists
```

A reader sees the old complete file or the new complete file. The three files
are saved independently; a crash between saves can leave e.g. a post that
references a user already persisted, but never a corrupt line. On load, records
with the wrong field count are skipped defensively.

---

## 9. Concurrency model

- `HttpServer` uses a fixed thread pool (`max(4, CPUs × 2)`).
- Repository mutating/read methods are `synchronized`; snapshots are written
  while holding the lock, so no save can interleave with another mutation of the
  same repository.
- Follow/like id sets use `ConcurrentHashMap.newKeySet()` for safe iteration by
  feed readers.
- `SessionManager` uses a `ConcurrentHashMap`; each session's flash is consumed
  under a small synchronized block.
- `RateLimiter` is synchronized per limiter instance.
- Locks are never held across repository boundaries: service calls repository,
  returns, then calls notification repository. This avoids lock-order inversion.
- Services are stateless apart from the rate limiter and the monotonic post
  timestamp generator (`AtomicLong`).

---

## 10. Security design

| Threat | Control | Where |
|--------|---------|-------|
| Password theft from disk | PBKDF2 + random salt; no plaintext | `PasswordHasher`, `users.tsv` |
| Timing attacks on hashes/CSRF | `MessageDigest.isEqual` | `PasswordHasher`, `CsrfProtection` |
| Session hijacking via script | `HttpOnly` cookie | `SessionManager` |
| CSRF | Session token + hidden field + central 403 | `Router`, `CsrfProtection` |
| Session fixation | New token on login | `SessionManager.login` |
| Stored/reflected XSS | Escape then constrained linkify; CSP | `HtmlEscaper`, `HtmlRenderer`, `Router` |
| Open redirect | Single-slash relative path allowlist | `Validator.safeRedirect` |
| Injection into TSV | Escaping + one record per line | `Tsv`, repositories |
| Brute-force posting/uploading | Sliding-window rate limits (20 posts, 5 videos) | `RateLimiter`, `PostService` |
| Malicious upload | Stream to disk, signature sniff, size/duration caps, UUID rename | `MultipartParser`, `MediaStore` |
| Path traversal | Strict UUID validation and static whitelist | `MediaStore.safeId`, `StaticAssets` |
| Username enumeration via login | Generic failure message | `AuthService.login` |
| Clickjacking | `X-Frame-Options: DENY` + CSP `frame-ancestors 'none'` | `Router` |
| MIME sniffing | `X-Content-Type-Options: nosniff` | `Router` |
| Caching private pages | `Cache-Control: no-store` | `Router` |
| Oversized request bodies | 1 MiB body cap | `FormParser` |

Residual risks are documented in the project report (no TLS in-app, in-memory
sessions, no email verification, no admin moderation).

---

## 11. Error handling

| Condition | Status | User experience |
|-----------|--------|-----------------|
| Unknown route/user/post/tag | 404 | Friendly "Page not found" / "chat could not be found" card |
| Invalid form data | 400 | Form re-rendered with a specific, escaped message |
| Missing/invalid CSRF | 403 | "Security check failed. Please refresh..." |
| Unauthorised edit/delete/bio | 403 | Explanation and home/search links |
| Bad login | 401 | Login form plus generic credentials error |
| Rate limit | 303 + flash | "You are posting too fast. Please wait a few minutes." |
| Invalid media | 303 + flash | Specific message: not an MP4, too large, too long, too many photos |
| Unsatisfiable range | 416 | Empty body with `Content-Range: bytes */size` |
| Unhandled exception | 500 | Generic message; server logs exception class only |
| Unsupported method | 405 | Friendly error page |

POST actions always redirect after success (303) to prevent duplicate
submissions, carrying a one-shot flash message in the session.
