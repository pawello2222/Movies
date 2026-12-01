# Movies — Architecture

How the app, the shared Kotlin core and the backend fit together, and how data moves between them. The diagrams are Mermaid and render on GitHub.

## Components

```mermaid
flowchart TB
  subgraph iOS["iOS app (SwiftUI)"]
    Views["Screens & components<br/>MovieList · MovieDetails · Favorites"]
    Host["StoreHost<br/>(@Observable bridge)"]
    Poster["PosterPipeline<br/>memory + disk, 1-day TTL"]
    Net["NetworkMonitor<br/>(NWPathMonitor)"]
  end

  subgraph Shared["Shared KMP module (Kotlin)"]
    Stores["MVI stores<br/>state · intents · pure reducers"]
    Repos["Repositories<br/>OfflineFirstMovieRepository<br/>LocalFirstFavoritesRepository"]
    Failover["FailoverMovieDataSource<br/>+ SourceHealthTracker (circuit breaker)"]
    BackendClient["Backend client (Ktor)"]
    TmdbClient["TMDB client (Ktor)"]
    Sync["FavoritesSyncer (outbox)"]
    DB[("SQLDelight<br/>catalog cache · favorites · user id")]
  end

  subgraph Server["Backend (Docker Compose)"]
    API["Spring Boot API<br/>/api/v1 · OpenAPI · Caffeine cache"]
    PG[("PostgreSQL 18")]
  end

  TMDB["TMDB API"]
  CDN["TMDB image CDN"]

  Views -- intents --> Host --> Stores
  Stores -- StateFlow → AsyncSequence (SKIE) --> Host -- state --> Views
  Views --> Poster --> CDN
  Net -- connectivity --> Stores
  Stores --> Repos
  Repos --> DB
  Repos --> Failover
  Failover -- primary --> BackendClient --> API
  Failover -- fallback --> TmdbClient --> TMDB
  Sync --> DB
  Sync --> BackendClient
  API --> PG
  API --> TMDB
```

## Layers (Clean Architecture)

| Layer | Lives in | Depends on | Contains |
|---|---|---|---|
| Presentation (UI) | `Mobile/iosApp` | Shared presentation | SwiftUI views and design system. Views render state and send intents; they hold no logic |
| Presentation (state) | `shared/presentation` | Domain | MVI stores: immutable `State`, sealed `Intent`, internal `Mutation`, and a pure reducer |
| Domain | `shared/domain` | nothing | Models, `DataError`, `AppHealth`, repository interfaces |
| Data | `shared/data` | Domain | Ktor clients and DTO mappers, the failover data source, SQLDelight DAOs, repositories, sync |
| Platform | `shared/platform`, `iosApp/Platform` | Domain | Clock, connectivity, configuration. Implemented natively and pushed into the graph |

`MoviesGraph` is the single composition root and uses constructor injection only. The iOS `AppEnvironment` builds it once at launch. Each screen asks the graph for its own store and closes it when the screen goes away, through `StoreHost`'s `isolated deinit`.

## MVI loop

```mermaid
flowchart LR
  V["View"] -- "Intent" --> S["Store.dispatch"]
  S -- "side effect<br/>(repository call)" --> R["Repository"]
  R -- "result" --> M["Mutation"]
  M --> Red["Reducer<br/>(State, Mutation) → State"]
  Red --> St["StateFlow&lt;State&gt;"]
  St -- "observe()" --> V
```

Reducers are pure functions and are tested without coroutines. Stores own a `StoreCore`. Composition instead of inheritance keeps each store's Swift API concrete: `state` is a typed `SkieSwiftStateFlow<MovieListState>`.

## Loading the movie list

```mermaid
sequenceDiagram
  participant V as MovieListView
  participant S as MovieListStore
  participant R as MovieRepository
  participant DB as SQLDelight
  participant F as Failover
  participant B as Backend
  participant T as TMDB

  V->>S: SelectCategory(upcoming)
  S->>R: cachedListing(upcoming)
  R->>DB: pages + fetched_at
  DB-->>S: cached movies (if any)
  S-->>V: items shown at once (status Refreshing if stale)
  alt cache is fresh (< 1 h)
    S-->>V: Idle, no network call
  else stale or missing
    S->>R: fetchPage(upcoming, 1)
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
    R-->>S: page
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

Feature packages `movies/`, `favorites/` and `common/`. TMDB responses map to a small domain model, which is cached and then mapped to API DTOs. Favorites are stored through Spring Data JDBC with a composite primary key `(user_id, movie_id)`. Every error is an RFC 9457 problem. See [Backend/README.md](../Backend/README.md) for the endpoint table and design decisions.

## Poster images

`PosterPipeline` is an actor:
1. **Memory:** checks an `NSCache` of downsampled images, keyed by URL and size.
2. **Disk:** checks the original bytes in `Caches/Posters/<sha256>`, using each file's modification date for freshness.
3. **Network:** downloads otherwise, sharing one in-flight task per URL.

Both tiers expire after **24 hours**. The `URLSession` runs without a `URLCache`, because TMDB's CDN headers allow caching for about a year and would bypass the expiry. Decoding and downsampling run off the actor through ImageIO (`@concurrent`). Expired files are swept at launch.
