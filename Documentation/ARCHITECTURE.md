# Movies — Architecture

How the app, the shared Kotlin core and the backend fit together, and how data moves between them. The diagrams are Mermaid and render on GitHub.

## Components

```mermaid
flowchart TB
  subgraph iOS["iOS app (SwiftUI)"]
    Views["Screens & components<br/>MovieList · MovieDetails · Favorites"]
    VM["ViewModels<br/>(ObservableStore bridge)"]
    Poster["PosterImageLoader<br/>memory + disk, 1-day revalidation"]
    Net["NetworkMonitor<br/>(NWPathMonitor)"]
  end

  subgraph Shared["Shared KMP module (Kotlin)"]
    Stores["MVI stores<br/>state · intents · pure reducers"]
    UseCases["Use cases<br/>ObserveMovieListing · RefreshMovieListing · ToggleFavorite · ObserveAppHealth …"]
    Repos["Repositories<br/>OfflineFirstMovieRepository<br/>LocalFirstFavoritesRepository"]
    Local["Local data sources<br/>(SQLDelight)"]
    Failover["FailoverMovieRemoteDataSource<br/>+ BackendCircuitBreaker"]
    BackendRemote["Backend remote data sources (Ktor)"]
    TmdbRemote["TMDB remote data source (Ktor)"]
    Sync["FavoritesSynchronizer (outbox)"]
    DB[("SQLite<br/>catalog cache · favorites · installation id")]
  end

  subgraph Server["Backend (Docker Compose)"]
    API["Spring Boot API<br/>/api/v1 · OpenAPI · Caffeine cache"]
    PG[("PostgreSQL 18")]
  end

  TMDB["TMDB API"]
  CDN["TMDB image CDN"]

  Views -- intents --> VM --> Stores
  Stores -- StateFlow → AsyncSequence (SKIE) --> VM -- state --> Views
  Views --> Poster --> CDN
  Net -- connectivity --> UseCases
  Stores --> UseCases --> Repos
  Repos --> Local --> DB
  Repos --> Failover
  Failover -- primary --> BackendRemote --> API
  Failover -- fallback --> TmdbRemote --> TMDB
  Sync --> Local
  Sync --> BackendRemote
  API --> PG
  API --> TMDB
```

## Layers (Clean Architecture)

| Layer | Lives in | Depends on | Contains |
|---|---|---|---|
| UI | `Mobile/iosApp` | Shared presentation | SwiftUI screens, content views and the design system. Views render state and send intents; they hold no logic |
| Presentation | `shared/presentation` | Domain use cases | MVI stores: immutable `State`, sealed `Intent`, internal `Mutation`, and a pure reducer |
| Domain | `shared/domain` | nothing | Models, `DataError`, repository interfaces, service ports (`Clock`, `ConnectivityMonitor`, `ErrorReporter`), and use cases holding the business rules (cache freshness, add-or-remove on toggle, app health, "Check Again") |
| Data | `shared/data` | Domain | Remote data sources (Ktor) with failover and a circuit breaker, local data sources (SQLDelight), repositories composing them, favorites sync |
| Platform | `shared/platform`, `iosApp/Data`, `iosApp/App` | Domain | Configuration and the implementations of the domain's service ports (system clock, connectivity, an `os.Logger` error reporter), provided by the host app to the container |

`MoviesContainer` is the shared composition root and uses constructor injection only. The iOS `DIContainer` builds it
once at launch, together with the iOS services (`PosterImageLoader`, `NetworkMonitor`). Each screen asks the container
for its store; its ViewModel (`ObservableStore`) starts the store when the view appears and closes it on release
(`isolated deinit`). [CONVENTIONS.md](CONVENTIONS.md) lists the naming rules and folder layout.

## MVI loop

```mermaid
flowchart LR
  V["View"] -- "Intent" --> S["Store.dispatch"]
  S -- "side effect" --> U["Use case"]
  U -- "result" --> M["Mutation"]
  M --> Red["Reducer<br/>(State, Mutation) → State"]
  Red --> St["StateFlow&lt;State&gt;"]
  St -- "observe()" --> V
```

Reducers are pure functions and are tested without coroutines. Stores own a `StoreCore`. Composition instead of inheritance keeps each store's Swift API concrete: `state` is a typed `SkieSwiftStateFlow<MovieListState>`.

## Loading the movie list

The list renders what the database holds. The store observes the cached listing of the selected category and only
asks the network to fill or refresh the cache; it never stitches network pages into its own state.

```mermaid
sequenceDiagram
  participant V as MovieListContent
  participant S as MovieListStore
  participant U as Use cases
  participant DB as SQLDelight
  participant F as Failover
  participant B as Backend
  participant T as TMDB

  V->>S: SelectCategory(upcoming)
  S->>U: ObserveMovieListing(upcoming)
  U->>DB: listing flow (pages + fetched_at, one transaction)
  DB-->>S: cached listing (if any) → items shown at once
  S->>U: CheckListingFreshness(listing)
  alt fresh (< 1 h)
    S-->>V: Idle, no network call
  else stale or missing
    S-->>V: Refreshing (or Loading when empty)
    S->>U: RefreshMovieListing(upcoming)
    U->>F: pages 1…N (N = pages already loaded, max 4 in flight)
    F->>B: GET /api/v1/movies?category=upcoming&page=…
    alt backend healthy
      B-->>F: MoviePageDto
    else network error / timeout / 5xx
      F->>F: open circuit (30 s, doubling, max 5 min) → AppHealth.LIMITED
      F->>T: GET /3/movie/upcoming?page=…
      T-->>F: TMDB page
    end
    U->>DB: replace all pages atomically
    DB-->>S: new listing → Idle
  end
  Note over S,V: If every source fails, cached items stay with refreshError set,<br/>or the empty list shows a full-screen error / offline state.
```

- **Revalidation keeps the list.** A stale cache, a retry, reconnecting or returning to the app reloads every page
  already loaded and swaps them in one transaction, so the list never shrinks under a scrolling user. Pull-to-refresh
  starts again from page 1.
- **Paging is guarded.** A next page is written only if it directly follows the last stored page. A next-page request
  that arrives during a refresh is remembered and runs afterwards.
- **Recovery.** Stores retry failed loads when the device comes back online. Returning to the foreground
  (`AppBecameActive`) re-checks freshness.

## Sources of truth

| Data | Owner | Device role | Backend role |
|---|---|---|---|
| Catalog (lists, details) | TMDB | Read-through cache, shown first and refreshed when stale | Proxy with a Caffeine cache and its own DTOs |
| Favorites | **The device** | Source of truth for the UI and for every write | Durable copy in PostgreSQL, kept in sync |

## Favorites sync

Every local write lands in SQLDelight immediately and marks the row with a sync state:

```mermaid
stateDiagram-v2
  [*] --> pending_add: add (new)
  pending_add --> synced: POST 201 / 409
  pending_add --> local_only: rejected (e.g. 404 unknown movie)
  pending_add --> [*]: remove before sync
  synced --> pending_delete: remove
  pending_delete --> synced: re-add before sync
  pending_delete --> [*]: DELETE 204 / 404
  synced --> pending_add: missing on server (repair)
```

- **Triggers:** app start, local changes (debounced 500 ms), connectivity regained, and the backend recovering.
- **Push, then pull:** pending changes go up first. Then server favorites the device doesn't know are adopted, and
  synced rows missing on the server are queued again. A movie with any local row, including a pending delete, is never
  re-adopted, and a server favorite whose details are still pending (`snapshotPending`) is adopted only once its
  details are known.
- **Only definitive answers are final.** An add answered with 400, 404 (unknown movie) or 422 becomes `local_only`; 409
  counts as synced. A delete is done on 204 or 404. Any other failure stops the pass and keeps the change pending.
  `local_only` favorites are offered to the backend again once per app start and after the backend recovers.
- **Failures:** only outages (network errors, timeouts, 5xx, unreadable responses) open the circuit breaker the
  catalog uses. A 401, 403 or 429 proves the backend is up, so it leaves the work pending without marking the backend
  down.

## Errors

Every failure is a typed `DataError`. Expected failures become state (an error screen, cached content with
`refreshError`, a favorites error with Retry). Unexpected exceptions become `DataError.Unknown` in state instead of a
stuck skeleton. Failed writes, sync passes and broken observations are sent to the injected `ErrorReporter`, which the
iOS app implements with `os.Logger`; observations of favorite ids re-subscribe with backoff.

## Backend

Feature packages `movies/` (with all TMDB code in `movies/tmdb/`), `favorites/` and `common/`. TMDB responses map to a small domain model, which is cached and then mapped to API DTOs. Favorites are stored through Spring Data JDBC with a composite primary key `(user_id, movie_id)`. Every error is an RFC 9457 problem. See [Backend/README.md](../Backend/README.md) for the endpoint table and design decisions.

## Poster images

`PosterImageLoader` (an actor) loads posters for display:
1. **Memory:** checks an `NSCache` of downsampled images, keyed by URL and size.
2. **Disk:** `PosterDiskCache` checks the original bytes in `Caches/Posters/<sha256>`, using each file's modification
   date for freshness.
3. **Network:** downloads otherwise, sharing one in-flight task per URL and cancelling it once nobody waits for it.

A poster younger than **24 hours** is served without touching the network. An older one is revalidated: the app
downloads it again and, if that fails (for example offline), keeps showing the stored copy, so posters of cached
lists and favorites stay available offline. A poster that failed to load retries when the device comes back online. The `URLSession` runs without a `URLCache`, because TMDB's CDN headers allow
caching for about a year and would bypass the expiry. `ImageDownsampler` decodes straight to display size with ImageIO,
off the actor (`@concurrent`); bytes are stored only after they decode, so a captive-portal page can't poison the
cache. A corrupt file is deleted and downloaded again. At launch, files unused for 30 days are removed.
