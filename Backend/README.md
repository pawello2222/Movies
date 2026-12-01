# Movies — Backend

A small Spring Boot service (Kotlin) that proxies TMDB through its own DTOs and stores users' favorites in PostgreSQL.

| | |
|---|---|
| Language & runtime | Kotlin 2.4.21 on JDK 25 (virtual threads) |
| Framework | Spring Boot 4.2.0: Web MVC, Validation, Actuator, Data JDBC, Cache |
| Storage | PostgreSQL 18, schema managed by Flyway |
| Caching | Spring Cache + Caffeine |
| API docs | springdoc-openapi 3.2.1 (OpenAPI 3.1, Swagger UI) |
| Tests | JUnit 6, MockMvcTester, MockRestServiceServer, Testcontainers |

## Prerequisites

- **Docker** with Compose v2 (Docker Desktop is fine). This is all you need to run the service.
- A **TMDB v4 API Read Access Token** from [TMDB settings → API](https://www.themoviedb.org/settings/api). It is the long token, not the short v3 API key.
- To build and test outside Docker: any JDK 17+ to launch Gradle. The build uses a JDK 25 toolchain, which Gradle downloads automatically if it isn't installed. Tests also need Docker running.

## Run with Docker

```bash
cd Backend
cp .env.example .env          # then set TMDB_API_KEY in .env
docker compose up --build -d
curl http://localhost:8080/actuator/health
# {"groups":["liveness","readiness"],"status":"UP"}
```

`compose.yaml` runs two services:

- `db`: `postgres:18` with a health check and the named volume `db-data`. It is published on `127.0.0.1:5432` for local development.
- `api`: built from the multi-stage `Dockerfile` (JDK 25 build, JRE 25 runtime, layered jar, non-root user). It starts once the database is healthy, its health check (defined in `compose.yaml`) polls `/actuator/health`, and it restarts on failure at most three times (`restart: on-failure:3`).

Base images (`eclipse-temurin:25-jdk`, `eclipse-temurin:25-jre`, `postgres:18`) are pinned by digest, with the tag in a comment next to each. To update one, look up the new digest with `docker buildx imagetools inspect <image>:<tag>` and replace it.

Only `TMDB_API_KEY` is required. The database name, credentials and host ports have defaults (see `.env.example`). If the key is missing or blank, the service refuses to start and says why. When the API doesn't come up, check `docker compose ps` and `docker compose logs api`.

Stop with `docker compose down`, or `docker compose down -v` to also delete the database volume.

### Run from source

```bash
docker compose up -d db                  # works without .env; or any PostgreSQL 18 at DB_URL
TMDB_API_KEY=… ./gradlew bootRun
```

`.env` is optional for Compose (`env_file` with `required: false`), so starting only the database never needs the key. The API still requires `TMDB_API_KEY` at startup.

| Variable | Default | Purpose |
|---|---|---|
| `TMDB_API_KEY` | none (required) | TMDB v4 read access token, sent as a bearer token |
| `DB_URL` | `jdbc:postgresql://localhost:5432/movies` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `movies` / `movies` | Database credentials |

TMDB base URLs, timeouts (connect 2 s, read 5 s), cache TTLs and sizes, and the pending-snapshot fill interval (1 minute) and batch size (100 movies) live in `src/main/resources/application.yaml` and can be overridden like any Spring property.

## API documentation

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI spec: <http://localhost:8080/v3/api-docs> (JSON) and <http://localhost:8080/v3/api-docs.yaml>
- Committed contract: [`openapi/openapi.yaml`](openapi/openapi.yaml)

The Postman collection in [`postman/`](postman/) runs a happy path and the error scenarios against a running instance. `baseUrl` defaults to `http://localhost:8080`, and each run uses a fresh anonymous `userId` unless one is set.

## Endpoints

All endpoints are under `/api/v1`. Every error is an RFC 9457 problem (`application/problem+json`).

| Method & path | Success | Errors |
|---|---|---|
| `GET /movies?category={now_playing\|upcoming\|top_rated}&page={1..500}&language=en-US` | 200 `MoviePageDto` | 400 invalid category, page or language · 502 · 503 · 504 |
| `GET /movies/{movieId}?language=en-US` | 200 `MovieDetailsDto`, including the best trailer or `null` | 400 non-positive id · 404 unknown movie · 502 · 503 · 504 |
| `GET /users/{userId}/favorites` | 200 `[FavoriteDto]`, newest first | 400 invalid UUID |
| `GET /users/{userId}/favorites/{movieId}` | 200 `FavoriteDto` | 400 · 404 not a favorite |
| `POST /users/{userId}/favorites` with `{"movieId": 550}` | 201 + `Location` (absolute URL of the new favorite) + `FavoriteDto` | 400 missing, fractional or non-positive id · 404 unknown movie · 409 already a favorite |
| `DELETE /users/{userId}/favorites/{movieId}` | 204 | 400 · 404 not a favorite |

Any endpoint can also answer 406 (an `Accept` header that rules out JSON) and 500; `POST` answers 415 for a body that isn't JSON, and an unsupported method on a known path is 405 with `Allow`.

- `category` binds case-insensitively. `page` defaults to 1 and `language` to `en-US`.
- `language` is an ISO 639-1 language, optionally with an ISO 3166-1 region (`en`, `en-US`). It is case-insensitive and normalised (`EN-us` → `en-US`), so equivalent tags share one cache entry. Codes that aren't real ISO codes are rejected with 400 rather than forwarded to TMDB: this bounds the cache key space and stops junk values from spending the TMDB quota. Rejecting is preferred over silently falling back to `en-US`, which would hide client bugs.
- `totalPages` is capped at 500 and `totalResults` at 10 000 (500 pages of 20), the most a client can actually page through.
- Image fields (`posterUrl` w500, `backdropUrl` w1280) are absolute URLs, or `null` when TMDB has no image. Nullable fields are always present.
- `FavoriteDto` carries `movieId`, `title`, `overview` (may be empty), `posterUrl`, `backdropUrl`, `releaseDate`, `voteAverage`, `voteCount` and `addedAt`, so a favorite adopted on a new device has everything a list row needs, plus `snapshotPending`. Favorites added before these fields existed have an empty overview and 0 votes. A favorite added while TMDB was unavailable has `snapshotPending: true` until its details are filled in: `title` and `overview` are then empty, `voteAverage` and `voteCount` 0, and the images and release date `null`, so the documented non-null fields stay non-null.
- The trailer is the best YouTube video: an official trailer first, then any trailer, then a teaser. Videos missing a key or type are skipped, and other odd TMDB values (a null vote count, a malformed date) degrade that value instead of failing the response.
- Upstream errors: TMDB 404 → 404. TMDB 429 (rate limited) → 503, passing on TMDB's `Retry-After` when it is valid. Any other TMDB failure, including 401 for a bad key, → 502. Timeouts, for the headers or the body, → 504. These apply to the catalog endpoints only: favorites never answer 502, 503 or 504 because of TMDB (see below).

A validation problem looks like this:

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "One or more values are invalid.",
  "instance": "/api/v1/movies",
  "errors": [{ "field": "category", "message": "must be one of: now_playing, upcoming, top_rated" }]
}
```

## Design decisions

**Spring Data JDBC instead of JPA.** A favorite is a single immutable row. Spring Data JDBC maps it to an immutable Kotlin `data class` with no proxies, lazy loading, dirty checking or session to reason about. The composite primary key `(user_id, movie_id)` is an embedded id. Because the id is assigned by the caller, inserts go through `JdbcAggregateOperations.insert` rather than `save`, which would issue an UPDATE.

**Feature packages.** The code lives in `movies/` (catalog service, DTOs, controller, with everything TMDB-specific in `movies/tmdb/`: client, DTOs, mapper, configuration, exceptions), `favorites/` (entity, repository, service, controller) and `common/` (configuration, problem handling, OpenAPI). Each controller implements an `…Api` interface that holds the HTTP mapping, validation and OpenAPI documentation, so the controller only contains behaviour.

**Three model layers for movies.** TMDB response DTOs are mapped to a small domain model, which is cached and then mapped to the API DTOs. The API shape doesn't depend on TMDB's, and favorites can snapshot the domain model, keeping the poster *path* so the image base URL stays configurable.

**Caching.** Spring Cache with Caffeine, one cache per kind of data, each with its own TTL and bounded size: movie lists 10 minutes, keyed by (category, page, normalised language), and movie details 1 hour, keyed by (movie id, normalised language). Adding a favorite and filling in pending snapshots reuse the details cache. Lookups use `@Cacheable(sync = true)`, so concurrent requests for the same missing key wait for one TMDB call instead of stampeding. Only successful responses are cached, so a TMDB outage isn't remembered. The one exception is negative caching: ids TMDB answers with 404 are remembered for 10 minutes (bounded to 10 000 ids, in any language), so repeated lookups of an unknown id don't spend the TMDB quota.

**Problem Details everywhere.** `GlobalExceptionHandler` extends Spring's `ResponseEntityExceptionHandler`, so framework errors (404 route, 405, 415, …) are problems too. Validation failures add an `errors` array with one entry per field or parameter, and every problem carries its request path as `instance`. Feature errors are `ErrorResponseException` subclasses (`MovieNotFoundException`, `FavoriteAlreadyExistsException`, …), so the handler doesn't need to know the features. The `type` member is omitted, which means `about:blank`: the status code says what went wrong and `detail` explains it.

**Favorites semantics: 201, 409, 204, 404.**

- Adding returns 201 with a `Location` header: the absolute URL of the new favorite, built from the current request, which `GET` answers.
- Adding a movie that is already a favorite returns **409** rather than silently succeeding, so the API never hides a conflict. The mobile sync treats 409 on add and 404 on delete as success, which makes the whole flow idempotent.
- The service checks for a duplicate first. The primary key is the safety net: a concurrent duplicate insert raises `DuplicateKeyException`, which also becomes 409.
- On add, the service looks the movie up in the cached catalog and stores a snapshot (title, overview, poster and backdrop paths, release date, rating and vote count). Listing favorites then needs no TMDB calls, and unknown movie ids get a real 404.
- **Favorites don't depend on TMDB being up.** When the catalog lookup fails for any reason other than a TMDB 404 (TMDB error or bad key, rate limiting, timeout), the favorite is still added, with a pending snapshot (all snapshot columns `NULL`, guarded by a check constraint) and `snapshotPending: true`. A TMDB outage therefore never turns into a 5xx from the favorites endpoints, which clients would read as "backend down". `FavoriteSnapshotFiller` runs every minute in the background, looks up the movies waiting longest (100 per run, through the details cache) and fills in every pending favorite of each; a failure on one movie only skips that movie, and three failures in a row end the run, so an outage costs three TMDB calls per run. If TMDB answers 404 for a pending movie, its pending favorites are removed: that is the outcome the add would have had with TMDB up, and the mobile sync treats a later 404 on re-add as a rejected favorite. Listing never fills snapshots itself, so it never waits for TMDB.
- A missing or `null` `movieId` is "is required"; a string, boolean or fractional number (`550.9`) is "must be an integer" rather than being truncated.

**The user is a path segment.** `/users/{userId}/favorites` makes ownership explicit, documents itself in Swagger and is easy to exercise in Postman. Users are anonymous: the app creates a UUID on first launch.

**API versioning.** Everything lives under `/api/v1`, apart from `/swagger-ui`, `/v3/api-docs` and `/actuator`. A breaking change gets `/api/v2` next to v1.

**Contract export.** The OpenAPI document is generated from the code by springdoc and committed as `openapi/openapi.yaml`, with sorted keys for stable diffs. `OpenApiContractTest` generates the spec and fails when it differs from the committed file, so contract changes show up in review. After an intended API change, regenerate the file and commit it:

```bash
./gradlew test --tests '*OpenApiContractTest' -PupdateOpenApi
```

**TMDB client.** A `RestClient` on the JDK `HttpClient`, with connect and read timeouts and the token as a bearer header. Spring enforces the read timeout on the body by closing the stream, which surfaces as a plain I/O error, so a small interceptor (`BodyReadTimeoutInterceptor`) reports a body read that fails after the deadline as a timeout (504) instead of a broken connection (502). Detail requests use `append_to_response=videos`, so the trailer costs no extra call. TMDB caps lists at 500 pages, so `totalPages` and `totalResults` are capped too.

**Formatting.** ktlint (Gradle plugin, IntelliJ IDEA style) follows the repository's root `.editorconfig` with 120-column lines. `./gradlew build` runs `ktlintCheck`, and `./gradlew ktlintFormat` fixes what it can.

## Tests

```bash
./gradlew build      # ktlint, compile with warnings as errors, all tests; Docker must be running
./gradlew test       # tests only
```

| Test | Covers |
|---|---|
| `MovieControllerTest`, `FavoriteControllerTest` | `@WebMvcTest` slices with MockMvcTester and a mocked service: happy paths, language normalisation, 400/404/405/406/409/502/503/504, `Retry-After`, required and fractional ids, Problem Details shape |
| `FavoriteServiceTest` | Unit tests: snapshot fields, pending snapshot when TMDB fails, times out or rate limits, TMDB 404 → 404 and nothing stored, 409 without a catalog lookup, concurrent duplicate insert → 409, 404s |
| `FavoriteSnapshotFillerTest` | Unit tests: fills every pending movie, removes movies TMDB doesn't know, skips a movie the catalog fails on, stops after three failures in a row, skips an unexpected failure |
| `FavoriteRepositoryTest` | `@DataJdbcTest` on Testcontainers PostgreSQL 18 (`@ServiceConnection`): insert and read, nullable fields, pending snapshot, pending movie ids (oldest first, limit), filling and deleting only pending rows, newest-first ordering, delete, primary key constraint |
| `TmdbClientTest` | `MockRestServiceServer`: mapping, best trailer, page and result caps, tolerant parsing, 404, 429 with `Retry-After`, 401/5xx, timeout, unreadable body |
| `TmdbTimeoutTest` | The production `tmdbRestClient` bean (JDK client) against a slow local server: late headers and a late body both become 504 |
| `TmdbPropertiesTest` | `ApplicationContextRunner`: startup fails on a blank `TMDB_API_KEY` and names it; the key never appears in `toString` |
| `TrailerSelectionTest` | Trailer preference order, incomplete videos |
| `FavoritesFlowTest` | `@SpringBootTest` on Testcontainers with a local TMDB stub: add → `GET` on `Location` → duplicate 409 → list → delete → delete 404, unknown movie, details and list caching, negative caching, failures not cached (502 then 200), adding while TMDB is down (201 with a pending snapshot, listed with placeholders) then filled once TMDB is back, and a pending unknown id removed |
| `OpenApiContractTest` | The committed `openapi/openapi.yaml` matches the generated spec |

No test needs a TMDB key or network access beyond pulling the `postgres:18` image.

## Limitations

- **No authentication.** Anyone who knows a user's UUID can read and change that user's favorites. Acceptable for anonymous per-device lists. Accounts would bring real identity, and the user would come from the token instead of the path.
- Favorites keep the snapshot taken when they were added (or when a pending one was filled in). Titles or ratings that change on TMDB later aren't refreshed.
- While TMDB is unavailable, any positive movie id can be added. Unknown ids are removed once TMDB answers again.
- Caches are in-process, so each instance has its own. Several instances would need a shared cache such as Redis.
- Only English is used for favorite snapshots. Catalog endpoints accept a `language` parameter.
