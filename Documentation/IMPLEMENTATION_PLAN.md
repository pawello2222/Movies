# Movies — Architecture & Implementation Plan

> Companion to [PRD.md](PRD.md). This is the build plan: repo layout, architecture, contracts, and milestones.
> Status: M0–M6 delivered for iOS and backend; M7 (Android) pending · Updated: 2026-12-01

## 1. Guiding decisions

| Area | Decision | Why |
|---|---|---|
| Self-contained | No external shared packages; no appearance customization (accents, fonts, icons) | The repo builds from a clean checkout; the scope stays on the requirements |
| Mobile architecture | **MVI + Clean Architecture**, shared **Kotlin Multiplatform** module holds domain, data and per-screen MVI stores | iOS now, Android later reuses ~everything except UI |
| UI | SwiftUI (iOS 18+, built with Xcode 27 / iOS 27 SDK); Jetpack Compose later | Native look and feel per platform, HIG and Material |
| Swift ↔ Kotlin | **SKIE** (Flows → `AsyncSequence`, sealed classes → Swift enums) | Idiomatic Swift without hand-written bridges |
| Networking (mobile) | **Ktor client** (Darwin engine on iOS) + kotlinx.serialization | De facto KMP standard; Ktor is banned only on the backend |
| Persistence (mobile) | **SQLDelight** | Typed SQL, mature native driver, reactive queries |
| DI | Hand-written composition roots (`MoviesContainer` in shared, `DIContainer` on iOS); no DI framework | Small object graph; fewer dependencies |
| Images (iOS) | Small custom poster loader, `PosterImageLoader` (memory + disk, 1-day TTL) | TMDB's CDN sends ~1-year cache headers, so `URLCache` alone can't enforce 1 day; ~200 testable lines vs a dependency |
| Backend | Kotlin + Spring Boot 4 (MVC, virtual threads), PostgreSQL, Flyway, Spring Data JDBC, Spring Cache + Caffeine, springdoc | Required stack; JDBC fits immutable Kotlin data classes better than JPA |
| API | REST under `/api/v1`, RFC 9457 Problem Details for errors | Clean separation from `/swagger-ui`, `/v3/api-docs`, `/actuator`; versioning from day one |
| Contract | Code-first (springdoc), exported `openapi.yaml` committed and drift-checked in CI | Live docs plus a reviewable contract in the repo |

## 2. Repository layout

```
Movies/
├── README.md                  overview, prerequisites, 3-step quick start, links to the other READMEs
├── Backend/                   standalone Gradle build (Spring Boot)
│   ├── src/…
│   ├── openapi/openapi.yaml   exported contract (generated, committed)
│   ├── Dockerfile
│   ├── compose.yaml           api + postgres
│   ├── .env.example           TMDB_API_KEY=…
│   ├── postman/               collection + local environment
│   └── README.md
├── Mobile/                    KMP Gradle build
│   ├── shared/                KMP module (commonMain, iosMain, jvmMain, tests)
│   ├── iosApp/                Movies.xcodeproj + Swift sources
│   ├── androidApp/            (later milestone)
│   ├── gradle/libs.versions.toml
│   └── README.md
├── Documentation/             PRD, this plan, ARCHITECTURE.md, Design/, diagrams
└── .github/workflows/         backend.yml, mobile.yml
```

- **No separate top-level `api/` folder.** The contract is generated from backend code, so it lives with the backend. A shared contract folder only pays off with contract-first code generation for several consumers. The mobile client also has to speak TMDB's shape, so it keeps small hand-written DTOs instead.
- **Two independent Gradle builds** (Backend, Mobile). They share nothing, so the backend's Docker build context is just `Backend/`, and mobile tooling never touches Spring.
- Top-level folders use CapitalCase. Gradle modules inside `Mobile/` keep KMP's lowercase conventions (`shared`, `iosApp`).

## 3. System overview

```mermaid
flowchart LR
  subgraph Device["iOS app"]
    UI["SwiftUI views"] -->|intents| Store["MVI stores (KMP)"]
    Store -->|state| UI
    Store --> UC["Use cases"]
    UC --> Repo["Repositories"]
    Repo --> DB[("SQLDelight cache + favorites")]
    Repo --> Failover["Failover data source"]
    Failover -->|primary| BE["Backend client"]
    Failover -->|fallback| TM["TMDB client"]
    Sync["Favorites sync (outbox)"] --> DB
    Sync --> BE
  end
  BE -->|/api/v1| API["Spring Boot API"]
  API --> PG[("PostgreSQL")]
  API -->|cached| TMDB["TMDB API"]
  TM --> TMDB
```

### Source of truth, per kind of data

| Data | Owner | Local role | Remote role |
|---|---|---|---|
| Movie catalog (lists, details) | TMDB (via backend or directly) | Read-through cache with TTL, shown immediately, then refreshed | Authoritative |
| Favorites | **Device (local-first)** | Source of truth for the UI and for writes | Durable replica in Postgres, kept in sync |

Favorites are local-first for three reasons:
- The app must stay fully functional, with add and remove working, when the backend is down.
- Identity is an anonymous per-device UUID, so no other device can write the same list.
- The backend copy still matters: it meets the persistence requirement and restores favorites if local data is lost.

If accounts are added later, this flips to server-authoritative with a local cache. The repository seam already allows that.

## 4. Backend

### 4.1 API (v1)

| Method & path | Success | Errors |
|---|---|---|
| `GET /api/v1/movies?category={now_playing\|upcoming\|top_rated}&page={1..500}` | 200 `MoviePageDto` | 400 invalid category or page · 502/504 upstream |
| `GET /api/v1/movies/{movieId}` | 200 `MovieDetailsDto` (includes the trailer if any) | 400 non-positive id · 404 unknown · 502/504 |
| `GET /api/v1/users/{userId}/favorites` | 200 `[FavoriteDto]`, newest first | 400 invalid UUID |
| `POST /api/v1/users/{userId}/favorites` body `{ "movieId": 123 }` | 201 + `Location` | 400 · 404 unknown movie · **409 already a favorite** |
| `DELETE /api/v1/users/{userId}/favorites/{movieId}` | 204 | 400 · 404 not a favorite |

- Errors use the `ProblemDetail` body everywhere, with field-level `errors[]` for validation failures.
- The user is a path segment, which makes ownership explicit, self-documenting in Swagger and easy to exercise in Postman. There's no auth, and that is listed as a known limitation.
- Duplicates get **409** (explicit), and the client's sync treats 409 on add and 404 on delete as success. The result is idempotent end-to-end without hiding conflicts in the API.
- On add, the backend looks the movie up (cached) and stores a **snapshot** (title, poster, year, rating). Listing favorites then needs no TMDB calls, and unknown IDs get a real 404.
- Response DTOs carry absolute `posterUrl` and `backdropUrl` values, so clients never deal with TMDB image config.

### 4.2 Structure

```
com.tersacore.movies
├── movies/      MovieController, MovieService, TmdbClient (RestClient), TmdbDtos, mappers, ApiDtos
├── favorites/   FavoriteController, FavoriteService, FavoriteRepository (Spring Data JDBC), Favorite
├── common/      GlobalExceptionHandler (ProblemDetail), validation, OpenApiConfig, CacheConfig, TmdbProperties
└── MoviesApplication.kt
```

- **TMDB client:** `RestClient` with connect and read timeouts, using the v4 read-access token as a bearer header. Config is `tmdb.api-key: ${TMDB_API_KEY}` and startup fails fast when it's missing.
- **Upstream error mapping:** TMDB 404 → 404, other TMDB failures → 502, timeouts → 504.
- **Caching:** Caffeine with a TTL per cache: movie lists 10 min, details 1 h. The cache key is (category, page, language).
- **Persistence:** table `favorite(user_id uuid, movie_id int, title, poster_path, release_date, vote_average, created_at, PRIMARY KEY(user_id, movie_id))`, managed by a Flyway migration. The primary key also enforces duplicates at the database level, as a safety net behind the 409 check.
- **Ops:** `/actuator/health` backs the Compose healthcheck.
- **Docs:** Swagger UI at `http://localhost:8080/swagger-ui.html`, spec at `/v3/api-docs`.

### 4.3 Docker

- Multi-stage `Dockerfile`: a Gradle build on JDK 25, then a JRE 25 runtime with layered jars and a non-root user.
- `compose.yaml` runs two services:
  - `db`: postgres:18 with a healthcheck and a named volume
  - `api`: `depends_on: db (healthy)`, env from `.env`, port 8080
- Run with `cp .env.example .env`, set the key, then `docker compose up --build`.

### 4.4 Tests

- `@WebMvcTest` controller slices, using MockMvcTester and a mocked service: status codes, validation, Problem Details shape.
- Favorites persistence: a `@DataJdbcTest` against **Testcontainers PostgreSQL** (`@ServiceConnection`). Covers CRUD, ordering, and the primary key constraint.
- `TmdbClient` against `MockRestServiceServer`: mapping, plus 404, 5xx and timeout behaviour.
- One `@SpringBootTest` end-to-end flow: add → duplicate 409 → list → delete → 404.
- A test exports `/v3/api-docs` and fails when it differs from the committed `openapi.yaml`.

## 5. Shared KMP module (`Mobile/shared`)

**Targets:** `iosArm64`, `iosSimulatorArm64`, `jvm` (fast host-side tests). `androidTarget` is added in the Android milestone. Adding it now would force everyone building for iOS to install the Android SDK.

```
shared/src/commonMain/kotlin/com/tersacore/movies/
├── domain/        models, DataError, repository interfaces, service ports (Clock, ConnectivityMonitor, ErrorReporter),
│                  use cases (ObserveMovieListing, RefreshMovieListing, ToggleFavorite, …)
├── data/
│   ├── remote/    MovieRemoteDataSource, FavoritesRemoteDataSource, FailoverMovieRemoteDataSource,
│   │              BackendCircuitBreaker; backend/ and tmdb/ data sources + DTOs + mappers
│   ├── local/     SQLDelight schema (.sq), MovieLocalDataSource, FavoritesLocalDataSource, installation id
│   ├── repository/ OfflineFirstMovieRepository, LocalFirstFavoritesRepository, backend status
│   └── sync/      FavoritesSynchronizer (outbox push + merge pull)
├── presentation/  StoreCore + one package per screen: state, intent, mutation, reducer, store
├── platform/      AppConfig and default implementations of the domain's ports
└── MoviesContainer.kt composition root
```

[CONVENTIONS.md](CONVENTIONS.md) holds the naming rules and the full, current folder layout.

### 5.1 MVI

- Each store exposes `state: StateFlow<State>`, `start()`, `dispatch(intent)` and `close()`, and calls use cases only.
- Intents → **pure reducer** `(State, Result) -> State`. Side effects run in the store's scope, on an injected dispatcher. Reducers are unit-tested without coroutines.
- Example: `MovieListState(category, items, paging: Idle | LoadingFirst | LoadingNext | EndReached | FirstPageError(e) | NextPageError(e), favoriteIds, isShowingCached)`.
- Intents: `SelectCategory`, `LoadNextPage`, `Retry`, `Refresh`, `ToggleFavorite(id)`.
- Paging guards: no concurrent loads, items deduped by id (TMDB repeats items across pages), page cap at 500.

### 5.2 Data source failover (swappable)

- `MovieRemoteDataSource` has two implementations: `BackendMovieRemoteDataSource` and `TmdbMovieRemoteDataSource`. `FailoverMovieRemoteDataSource` wraps the backend and an optional fallback.
- **Failover triggers:** transport errors, timeouts and 5xx from the backend. The backend is then marked unhealthy for a cool-down (circuit breaker, starting at 30 s with backoff) and the fallback answers. Calls skip the backend until the cool-down expires.
- **No failover** on 4xx such as 404: those are real answers.
- Configuration selects the mode: `backend+tmdb` (default), `backend only` (no TMDB key), or `tmdb only` (no backend URL). This also makes the data source swappable through configuration.
- `BackendCircuitBreaker` + `ConnectivityMonitor` → `AppHealth` (via `ObserveAppHealthUseCase`), one of:
  - `Normal`
  - `LimitedMode`: backend down, using TMDB
  - `Offline`: showing cached content

### 5.3 Offline-first catalog

- SQLDelight tables `movie` (snapshot fields + `fetched_at`) and `category_page(category, page, position, movie_id, fetched_at)`.
- **First page:** emit the cache immediately, then refresh. On failure, keep the cache and raise the offline or limited flag. With no cache at all, show an error or the offline empty state.
- **Details:** list items already carry overview, year and rating, so details for any listed movie render offline at once. A network fetch adds the trailer and extras when it can.
- **TTL:** catalog pages stay fresh for 1 h. Stale data is still shown while revalidating.

### 5.4 Local-first favorites + sync

- `favorite(movie_id PK, snapshot…, created_at, sync_state: synced | pending_add | pending_delete)`. Rows marked pending delete are hidden from the UI.
- `ToggleFavorite` writes locally right away (an optimistic UI that is also the source of truth) and enqueues a sync.
- **Sync triggers (`FavoritesSynchronizer`):** app start, connectivity regained, backend healthy again, and a debounced trigger after local changes.
- **Push:** POST and DELETE requests. 409 on add or 404 on delete counts as success. Failures stay pending.
- **Pull merge:** server items not known locally and not pending delete are added. Local synced items missing on the server are re-pushed (this covers a server database reset).
- `userId` is a UUID created on first launch and stored in `app_meta`.

### 5.5 Errors

`DataError` is a sealed type: `Offline`, `Timeout`, `NotFound`, `Unauthorized` (bad TMDB key), `Server(code)`, `Serialization`, `Unknown`. The shared module never produces user-facing strings; each platform maps errors to localized copy.

## 6. iOS app (`Mobile/iosApp`)

- **Project setup:**
  - Xcode project using file-system-synchronized groups
  - deployment target iOS 18.0, Swift 6, strict concurrency complete, MainActor default isolation
  - shared framework built by the Gradle `embedAndSignAppleFrameworkForXcode` run-script phase (no CocoaPods, no SPM wrapper)
- **Config:** `Config.xcconfig` does `#include? "Secrets.xcconfig"`, an optional include, so a missing file never breaks the build.
  - `Secrets.example.xcconfig` is committed with `TMDB_ACCESS_TOKEN`, `BACKEND_BASE_URL` (default `http://localhost:8080`).
  - Values flow through `INFOPLIST_KEY_*` into `AppConfig`.
  - Debug enables ATS `NSAllowsLocalNetworking` so the app can reach the backend on localhost.

```
iosApp/Movies/
├── App/           MoviesApp, AppRootView, DI/DIContainer, Navigation/, Status/AppStatusViewModel, Logging/
├── Data/          Images/ (PosterImageLoader, PosterDiskCache, ImageDownsampler), Connectivity/NetworkMonitor
├── Features/
│   ├── MovieList/    MovieListScreen, MovieListContent, MovieListViewModel, Components/
│   ├── MovieDetails/ MovieDetailsScreen, MovieDetailsContent, MovieDetailsViewModel, Components/ (trailer player)
│   └── Favorites/    FavoritesScreen, FavoritesViewModel, Components/
├── Presentation/  MVI/ObservableStore, Design/ (components, modifiers, styles), Theme/, Formatting/, Localization/
└── Resources/     Localizable.xcstrings, Assets (app icon)
```

- **Store bridge:** `ObservableStore` is `@MainActor @Observable`; each feature's ViewModel is a typealias over it. It iterates `store.state` (a SKIE AsyncSequence) in a task tied to the view's lifetime and exposes `send(_ intent)`. Views stay purely declarative.
- **Navigation:** a `NavigationStack` per tab with a typed `Route`. The list → details **zoom transition** uses `matchedTransitionSource(id:in:)` + `.navigationTransition(.zoom(sourceID:in:))`.
- **Infinite scroll:** `LazyVGrid`. `LoadNextPage` is sent when the footer comes into view, and the footer shows a loader or an inline retry. The store remembers a request that arrives during a refresh.
- **Poster loader (`PosterImageLoader`):**
  - an actor with a memory tier (`NSCache`, decoded and downsampled through ImageIO) and a disk tier (`Caches/Posters/<sha256>`)
  - **expiry after 24 h** based on file date and an injected clock: an expired poster is downloaded again, and the
    stored copy is the fallback when that fails (offline)
  - in-flight request de-duplication, and a sweep of long-unused files at launch
- **Degraded state:** a global non-blocking pill or banner driven by `AppStatusStore` ("Offline — showing saved content", "Limited mode"). Cached content stays interactive.
- **HIG and accessibility:** Dynamic Type, VoiceOver labels and hints (e.g. "Add to favorites"), Reduce Motion (falls back to a crossfade), 44 pt hit targets, light and dark appearance, haptic on favorite.

## 7. Testing strategy

| Layer | Tooling | Coverage |
|---|---|---|
| Shared reducers & stores | kotlin.test, coroutines-test, Turbine | Every intent and state transition, paging guards, dedupe |
| Mappers | kotlin.test + JSON fixtures | Backend and TMDB DTOs → domain, nulls and missing fields |
| API clients | Ktor `MockEngine` | Status → `DataError` mapping, query building |
| Failover | Fakes + test clock | Triggers, cool-down, no failover on 4xx, health emission |
| Repositories & sync | SQLDelight in-memory driver (JVM) | Cache-then-refresh, offline fallback, outbox, merge |
| iOS | Swift Testing | Poster loader TTL and dedupe, error localization, screen snapshots |
| iOS UI smoke | XCUITest with `-UITestFixtures` (fixture data source) | List → details → favorite → favorites tab |
| Backend | JUnit 5, MockMvcTester, Testcontainers | See §4.4 |

## 8. Dependencies (pin exact versions at scaffold)

Current stable versions found while planning; re-verify when scaffolding.

| Where | Dependency | Version (approx.) |
|---|---|---|
| Toolchain | Xcode / iOS SDK | 27.2 / iOS 27 (min iOS 18) |
| Toolchain | Kotlin | 2.4.2x (must match SKIE support) |
| Shared | SKIE | 0.10.15+ |
| Shared | Ktor client (core, darwin, content-negotiation, logging) | 3.6.x |
| Shared | kotlinx-coroutines, kotlinx-serialization, kotlinx-datetime | latest |
| Shared | SQLDelight (native driver, sqlite driver for JVM tests, coroutines ext) | 2.4.x |
| Shared tests | Turbine, ktor-client-mock | latest |
| Backend | Spring Boot (web, validation, actuator, data-jdbc, cache), Flyway, PostgreSQL driver, Caffeine | 4.2.x |
| Backend | springdoc-openapi-starter-webmvc-ui | 3.2.x |
| Backend tests | Testcontainers (postgresql, junit-jupiter) | latest |
| Runtime | JDK 25 LTS (Gradle toolchains), postgres:18 | — |

The iOS app has no third-party Swift dependencies.

## 9. Milestones

The backend (M1) and shared core (M2) are independent and can be built in parallel.

| # | Milestone | Done when |
|---|---|---|
| M0 | **Bootstrap**: git init, layout, ignore and attribute files, README skeletons, `AGENTS.md`, GitHub repo | Repo pushed to GitHub. CI workflows land with the first real builds in M1/M2, so there are no placeholder jobs |
| M1 | **Backend**: TMDB client, movie endpoints, caching, error handling → favorites + Flyway + Postgres → OpenAPI export → Docker / Compose → tests → Postman → README | `docker compose up` serves Swagger. All tests are green. The Postman happy path and error scenarios pass |
| M2 | **Shared core**: domain, errors, MVI base → TMDB + backend clients → failover + health → SQLDelight cache + repos → favorites sync → stores | `jvmTest` and `iosSimulatorArm64Test` are green, with reducers and stores fully covered |
| M3 | **iOS shell**: Xcode project, Gradle integration, xcconfig secrets, `DIContainer`, tokens, tab bar, `ObservableStore` | App launches. Store state renders. Builds from a clean checkout |
| M4 | **iOS features**: list (filter, infinite scroll, poster loader) → details (zoom, trailer) → favorites → global status banner and all states | Every screen matches the designs in all states |
| M5 | **Quality pass**: Swift tests, UI smoke test, accessibility audit, Instruments scroll and memory check, offline / backend-down / TMDB-down manual matrix | Matrix passes. No warnings. Tests are green |
| M6 | **Docs**: root, Mobile and Backend READMEs (architecture, decisions, limitations, future work), architecture diagram, CI green | A fresh clone followed step by step works |
| M7 | **Android** (later): `androidTarget` + Compose app on the same stores, Material 3 | Feature parity |

## 10. Known limitations to document

- The TMDB token is embedded in the app for the direct fallback, so it can be extracted from the binary. It should be a read-only v4 token and is acceptable for this scope. With more time, all TMDB traffic would go through the backend, using App Attest.
- There is no authentication. The anonymous `userId` sits in the path, so anyone who knows a UUID can read that user's favorites.
- Only English copy (strings are catalogued and ready for localization). TMDB `language` follows the device locale where TMDB supports it.

## 11. Delivery notes

- **Delivered as planned:** M0–M6. Architecture details now live in [ARCHITECTURE.md](ARCHITECTURE.md).
- **Store effects dropped:** one-shot store effects (§5.1) were removed. The iOS UI drives haptics from state changes, so nothing consumed them.
- **`local_only` sync state added:** favorites the backend definitively rejects stay on the device. They are offered
  again once per app start and after the backend recovers, never on every pass.
- **Audit pass (2026-12-01):** three independent reviews of backend, shared and iOS code. Every bug and risk found was
  fixed with regression tests: sync, paging, failover, error mapping, UI states, accessibility and the poster cache.
  Formatting is now enforced (ktlint and swift-format at 120 columns), Swift warnings are errors, and screen
  snapshot tests cover every state.
- **Architecture audit (2026-12-01):** a second, structural review of architecture, state management, UI/UX and clean
  code. Business rules moved from repositories and stores into use cases, and the domain layer no longer depends on
  platform code. The movie list now renders the database instead of stitching pages in memory, and revalidation keeps
  the loaded pages. Sync treats only definitive server answers as final. Errors are reported instead of swallowed.
  Stores recover on reconnect and on returning to the app. Favorites gained a sealed state with Retry, and posters
  stay available offline after a day. The backend accepts favorites while TMDB is down and fills in their details
  later.
- **CI:** workflows live in `.github/workflows`. The iOS job builds without secrets, so it covers compile and tests but not live data.

## 12. Open items

- ~~Spring Data JDBC vs JPA~~: decided on **Spring Data JDBC**. ~~Custom poster loader vs Kingfisher~~: decided on **custom**. JDK 25 for the backend.
- Confirm the designs (Documentation/Design/) before M4.

## 13. Backlog

Improvements found in the architecture audit (2026-12-01) and not yet done. None blocks a requirement; each is a
polish or robustness item.

**Shared module**
- **One "today" for release status.** Release status is computed when a screen's data changes, and only the movie list
  re-checks it on returning to the app. Favorites and details can show a movie as unreleased after its release date
  until their data changes. Provide a single date stream from the injected clock (ticking at midnight and on
  foreground) that every store combines with its data.

**iOS app**
- **Trailer failures.** The player loads a local HTML wrapper, so the web view always reports success. Use the YouTube
  IFrame API's `onReady` / `onError` events through a script message handler, plus a timeout, so the "Couldn't play
  the trailer" fallback appears when offline or when embedding is blocked. Present the sheet with `.sheet(item:)` and
  show "Open in YouTube" once.
- **Screen / content split.** Add `FavoritesContent` and let `MovieDetailsContent` take the whole state, so snapshot
  tests render the real content views instead of copies. Then add snapshots for details unavailable, details offline
  and the full-screen details loading state.
- **Details screen.** An inline navigation title (for the bar after scrolling and for VoiceOver), a calm offline note
  instead of the error card when the extras fail offline, and copy that names what is missing ("Trailer and extras
  unavailable").
- **Layout.** An adaptive grid so landscape isn't two oversized columns; compact rows (thumbnail and text) at
  accessibility text sizes instead of one full-width poster per screen; a category control that scales with Dynamic
  Type.
- **Paging trigger.** Replace the per-card `onAppear` on the last cards with a single footer sentinel.
- **Poster loader.** Move disk reads and writes off the actor so they don't serialise loads, and let only the
  downloading task write the file.
- **Tests.** Unit tests for `ObservableStore` (start, refresh completion, close on release), and a check that every
  string catalog key is used.
