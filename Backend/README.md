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
- `api`: built from the multi-stage `Dockerfile` (JDK 25 build, JRE 25 runtime, layered jar, non-root user). It starts once the database is healthy, and its own health check polls `/actuator/health`.

Only `TMDB_API_KEY` is required. The database name, credentials and host ports have defaults (see `.env.example`). If the key is missing or blank, the service refuses to start and says why.

Stop with `docker compose down`, or `docker compose down -v` to also delete the database volume.

### Run from source

```bash
docker compose up -d db                  # or any PostgreSQL 18 at DB_URL
TMDB_API_KEY=… ./gradlew bootRun
```

| Variable | Default | Purpose |
|---|---|---|
| `TMDB_API_KEY` | none (required) | TMDB v4 read access token, sent as a bearer token |
| `DB_URL` | `jdbc:postgresql://localhost:5432/movies` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `movies` / `movies` | Database credentials |

TMDB base URLs, timeouts (connect 2 s, read 5 s) and cache sizes live in `src/main/resources/application.yaml` and can be overridden like any Spring property.

## API documentation

- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI spec: <http://localhost:8080/v3/api-docs> (JSON) and <http://localhost:8080/v3/api-docs.yaml>
- Committed contract: [`openapi/openapi.yaml`](openapi/openapi.yaml)

The Postman collection in [`../Postman`](../Postman) runs a happy path and the error scenarios against a running instance.

## Endpoints

All endpoints are under `/api/v1`. Every error is an RFC 9457 problem (`application/problem+json`).

| Method & path | Success | Errors |
|---|---|---|
| `GET /movies?category={now_playing\|upcoming\|top_rated}&page={1..500}&language=en-US` | 200 `MoviePageDto` | 400 invalid category, page or language · 502 · 504 |
| `GET /movies/{movieId}?language=en-US` | 200 `MovieDetailsDto`, including the best trailer or `null` | 400 non-positive id · 404 unknown movie · 502 · 504 |
| `GET /users/{userId}/favorites` | 200 `[FavoriteDto]`, newest first | 400 invalid UUID |
| `POST /users/{userId}/favorites` with `{"movieId": 550}` | 201 + `Location: /api/v1/users/{userId}/favorites/{movieId}` + `FavoriteDto` | 400 missing or non-positive id · 404 unknown movie · 409 already a favorite · 502 · 504 |
| `DELETE /users/{userId}/favorites/{movieId}` | 204 | 400 · 404 not a favorite |

- `category` binds case-insensitively. `page` defaults to 1 and `language` to `en-US`.
- Image fields (`posterUrl` w500, `backdropUrl` w1280) are absolute URLs, or `null` when TMDB has no image.
- The trailer is the best YouTube video: an official trailer first, then any trailer, then a teaser.
- Upstream errors: TMDB 404 → 404. Any other TMDB failure, including 401 for a bad key, → 502. Timeouts → 504.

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

**Feature packages.** The code lives in `movies/` (TMDB client, catalog service, DTOs, controller), `favorites/` (entity, repository, service, controller) and `common/` (configuration, problem handling, OpenAPI). Each controller implements an `…Api` interface that holds the HTTP mapping, validation and OpenAPI documentation, so the controller only contains behaviour.

**Three model layers for movies.** TMDB response DTOs are mapped to a small domain model, which is cached and then mapped to the API DTOs. The API shape doesn't depend on TMDB's, and favorites can snapshot the domain model, keeping the poster *path* so the image base URL stays configurable.

**Caching.** Spring Cache with Caffeine, one cache per kind of data, each with its own TTL and bounded size: movie lists 10 minutes, keyed by (category, page, language), and movie details 1 hour, keyed by (movie id, language). Adding a favorite reuses the details cache. Only successful responses are cached, so a TMDB outage isn't remembered.

**Problem Details everywhere.** `GlobalExceptionHandler` extends Spring's `ResponseEntityExceptionHandler`, so framework errors (404 route, 405, 415, …) are problems too. Validation failures add an `errors` array with one entry per field or parameter, and every problem carries its request path as `instance`. Feature errors are `ErrorResponseException` subclasses (`MovieNotFoundException`, `FavoriteAlreadyExistsException`, …), so the handler doesn't need to know the features. The `type` member is omitted, which means `about:blank`: the status code says what went wrong and `detail` explains it.

**Favorites semantics: 201, 409, 204, 404.**

- Adding returns 201 with a `Location` header.
- Adding a movie that is already a favorite returns **409** rather than silently succeeding, so the API never hides a conflict. The mobile sync treats 409 on add and 404 on delete as success, which makes the whole flow idempotent.
- The service checks for a duplicate first. The primary key is the safety net: a concurrent duplicate insert raises `DuplicateKeyException`, which also becomes 409.
- On add, the service looks the movie up in the cached catalog and stores a snapshot (title, poster path, release date, rating). Listing favorites then needs no TMDB calls, and unknown movie ids get a real 404.

**The user is a path segment.** `/users/{userId}/favorites` makes ownership explicit, documents itself in Swagger and is easy to exercise in Postman. Users are anonymous: the app creates a UUID on first launch.

**API versioning.** Everything lives under `/api/v1`, apart from `/swagger-ui`, `/v3/api-docs` and `/actuator`. A breaking change gets `/api/v2` next to v1.

**Contract export.** The OpenAPI document is generated from the code by springdoc and committed as `openapi/openapi.yaml`, with sorted keys for stable diffs. `OpenApiContractTest` generates the spec and fails when it differs from the committed file, so contract changes show up in review. After an intended API change, regenerate the file and commit it:

```bash
./gradlew test --tests '*OpenApiContractTest' -PupdateOpenApi
```

**TMDB client.** A `RestClient` on the JDK `HttpClient`, with connect and read timeouts and the token as a bearer header. Detail requests use `append_to_response=videos`, so the trailer costs no extra call. TMDB caps lists at 500 pages, so `totalPages` is capped too.

## Tests

```bash
./gradlew build      # compiles with warnings as errors and runs all tests; Docker must be running
./gradlew test       # tests only
```

| Test | Covers |
|---|---|
| `MovieControllerTest`, `FavoriteControllerTest` | `@WebMvcTest` slices with MockMvcTester and a mocked service: happy paths, 400/404/409/502/504, Problem Details shape |
| `FavoriteRepositoryTest` | `@DataJdbcTest` on Testcontainers PostgreSQL 18 (`@ServiceConnection`): insert and read, nullable fields, newest-first ordering, delete, primary key constraint |
| `TmdbClientTest` | `MockRestServiceServer`: mapping, best trailer, page cap, 404, 401/429/5xx, timeout, unreadable body |
| `TrailerSelectionTest` | Trailer preference order |
| `FavoritesFlowTest` | `@SpringBootTest` on Testcontainers with a local TMDB stub: add → duplicate 409 → list → delete → delete 404, unknown movie, details caching |
| `OpenApiContractTest` | The committed `openapi/openapi.yaml` matches the generated spec |

No test needs a TMDB key or network access beyond pulling the `postgres:18` image.

## Limitations

- **No authentication.** Anyone who knows a user's UUID can read and change that user's favorites. Acceptable for anonymous per-device lists. Accounts would bring real identity, and the user would come from the token instead of the path.
- Favorites keep the snapshot taken when they were added. Titles or ratings that change on TMDB later aren't refreshed.
- Caches are in-process, so each instance has its own. Several instances would need a shared cache such as Redis.
- Only English is used for favorite snapshots. Catalog endpoints accept a `language` parameter.
