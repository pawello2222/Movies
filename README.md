# Movies

A native mobile app for browsing the latest movies by category (Now Playing, Upcoming, Top Rated), opening details with a trailer, and saving favorites. It's backed by a small Spring Boot service and keeps working offline or when the service is down.

| Part | Stack | Docs |
|---|---|---|
| iOS app | SwiftUI (iOS 18+) on a shared Kotlin Multiplatform core (MVI + Clean Architecture) | [Mobile/README.md](Mobile/README.md) |
| Backend | Kotlin, Spring Boot 4, PostgreSQL, Docker Compose, OpenAPI | [Backend/README.md](Backend/README.md) |
| API collection | Postman (happy path + error scenarios) | [Backend/postman/](Backend/postman/) |
| Architecture | Components, MVI loop, data flow, sync | [Documentation/ARCHITECTURE.md](Documentation/ARCHITECTURE.md) |
| Product & design | PRD, implementation plan, designs and tokens | [Documentation/](Documentation/) |

Movie data comes from [The Movie Database (TMDB)](https://developer.themoviedb.org/docs).

## Quick start

You need Docker, Xcode 27+ and a JDK 17+. Run the commands from the repository root.

1. **Get a TMDB token.** Sign in at [themoviedb.org](https://www.themoviedb.org/settings/api), request an API key, and
   copy the **API Read Access Token**: the long token, not the short "API Key". The same token is used by the backend
   and the app.

2. **Backend.** Copy the template and paste the token after `TMDB_API_KEY=` in `Backend/.env`:

   ```bash
   cp Backend/.env.example Backend/.env
   ```

   Then start the service and its database:

   ```bash
   docker compose -f Backend/compose.yaml up --build -d    # Swagger UI: http://localhost:8080/swagger-ui.html
   ```

3. **iOS app.** Copy the template and paste the token after `TMDB_ACCESS_TOKEN =` in
   `Mobile/iosApp/Configuration/Secrets.xcconfig`:

   ```bash
   cp Mobile/iosApp/Configuration/Secrets.example.xcconfig Mobile/iosApp/Configuration/Secrets.xcconfig
   ```

   Debug simulator builds use the Docker backend from step 2 at `http://localhost:8080` automatically; set
   `BACKEND_BASE_URL` only to point somewhere else. Then open the project and run the **Movies** scheme on an iPhone
   simulator:

   ```bash
   open Mobile/iosApp/Movies.xcodeproj
   ```

**Copy, don't rename, the templates.** The files you create (`Backend/.env`, `Secrets.xcconfig`) hold your token and are
gitignored, so they never get committed. The `.example` templates stay in the repository for the next person.

Both parts are optional for each other. Without the backend the app talks to TMDB directly; without a token in the app
it uses only the backend. [Mobile/README.md](Mobile/README.md) lists every combination.

## Repository layout

```
Backend/        Spring Boot service (standalone Gradle build, Dockerfile, compose.yaml, OpenAPI contract, Postman collection)
Mobile/         Kotlin Multiplatform build: shared/ core + iosApp/ (androidApp/ later)
Documentation/  PRD, architecture, implementation plan, designs
Scripts/        Helper scripts (app icon rendering, demo data for snapshots)
```
