# Movies — Architecture

How the app, the shared Kotlin core and the backend fit together, and how data moves between them. The diagrams are Mermaid and render on GitHub.

## Components

```mermaid
flowchart TB
  subgraph iOS["iOS app (SwiftUI)"]
    Views["Screens & components<br/>MovieList · MovieDetails · Favorites"]
    VM["ViewModels<br/>(ObservableStore bridge)"]
    Poster["PosterImageLoader<br/>memory + disk, 1-day TTL"]
    Net["NetworkMonitor<br/>(NWPathMonitor)"]
  end

  subgraph Shared["Shared KMP module (Kotlin)"]
    Stores["MVI stores<br/>state · intents · pure reducers"]
    UseCases["Use cases<br/>LoadMovieListing · ToggleFavorite · ObserveAppHealth …"]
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
  Net -- connectivity --> Stores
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
| Domain | `shared/domain` | nothing | Models, `DataError`, repository interfaces, and use cases holding the business rules (cache freshness, app health, favorites) |
| Data | `shared/data` | Domain | Remote data sources (Ktor) with failover and a circuit breaker, local data sources (SQLDelight), repositories composing them, favorites sync |
| Platform | `shared/platform`, `iosApp/Data` | Domain | Configuration, clock and connectivity, implemented by the host app and pushed into the container |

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

```mermaid
sequenceDiagram
  participant V as MovieListContent
  participant S as MovieListStore
  participant U as LoadMovieListingUseCase
  participant R as MovieRepository
  participant DB as SQLDelight
  participant F as Failover
  participant B as Backend
  participant T as TMDB

  V->>S: SelectCategory(upcoming)
  S->>U: invoke(upcoming)
  U->>R: cachedListing(upcoming)
  R->>DB: pages + fetched_at
  DB-->>U: cached movies (if any)
  U-->>S: Cached(listing, isStale)
  S-->>V: items shown at once (status Refreshing if stale)
  alt cache is fresh (< 1 h)
    S-->>V: Idle, no network call
  else stale or missing
    U->>R: fetchPage(upcoming, 1)
    R->>F: moviePage
    F->>B: GET /api/v1/movies?category=upcoming&page=1
    alt backend healthy
      B-->>F: MoviePageDto
    else network error / timeout / 5xx
      F->>F: open circuit (30 s, doubling, max 5 min) → AppHealth.LIMITED
      F->>T: GET /3/movie/upcoming?page=1
      T-->>F: TMDB page
    end
    F-->>R: MoviePage
    R->>DB: replace category cache
    R-->>U: page
    U-->>S: Fetched(page)
    S-->>V: Idle with fresh items
  end
  Note over S,V: If every source fails: cached items stay (isShowingCachedContent),<br/>or FirstPageFailed shows a full-screen error / offline state.
```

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
- **Push, then pull:** pending changes go up first. Then server favorites the device doesn't know are adopted, and synced rows missing on the server are queued again.
- **Failures:** network errors, timeouts and 5xx stop the pass and leave the work pending. They also feed the same circuit breaker that the catalog uses.

## Backend

Feature packages `movies/` (with all TMDB code in `movies/tmdb/`), `favorites/` and `common/`. TMDB responses map to a small domain model, which is cached and then mapped to API DTOs. Favorites are stored through Spring Data JDBC with a composite primary key `(user_id, movie_id)`. Every error is an RFC 9457 problem. See [Backend/README.md](../Backend/README.md) for the endpoint table and design decisions.

## Poster images

`PosterImageLoader` (an actor) loads posters for display:
1. **Memory:** checks an `NSCache` of downsampled images, keyed by URL and size.
2. **Disk:** `PosterDiskCache` checks the original bytes in `Caches/Posters/<sha256>`, using each file's modification
   date for freshness.
3. **Network:** downloads otherwise, sharing one in-flight task per URL and cancelling it once nobody waits for it.

Both tiers expire after **24 hours**. The `URLSession` runs without a `URLCache`, because TMDB's CDN headers allow
caching for about a year and would bypass the expiry. `ImageDownsampler` decodes straight to display size with ImageIO,
off the actor (`@concurrent`); bytes are stored only after they decode, so a captive-portal page can't poison the
cache. Expired files are swept at launch.
