# Movies

A native mobile app for browsing the latest movies by category (Now Playing, Upcoming, Top Rated), opening details with a trailer, and saving favorites. It's backed by a small Spring Boot service and keeps working offline or when the service is down.

| Part | Stack | Docs |
|---|---|---|
| iOS app | SwiftUI (iOS 18+) on a shared Kotlin Multiplatform core (MVI + Clean Architecture) | [Mobile/README.md](Mobile/README.md) |
| Backend | Kotlin, Spring Boot 4, PostgreSQL, Docker Compose, OpenAPI | [Backend/README.md](Backend/README.md) |
| API collection | Postman (happy path + error scenarios) | [Postman/](Postman/) |
| Architecture | Components, MVI loop, data flow, sync | [Documentation/ARCHITECTURE.md](Documentation/ARCHITECTURE.md) |
| Product & design | PRD, implementation plan, designs and tokens | [Documentation/](Documentation/) |

Movie data comes from [The Movie Database (TMDB)](https://developer.themoviedb.org/docs).

## Quick start

You need Docker, Xcode 27+, a JDK 17+ and a [TMDB API Read Access Token](https://www.themoviedb.org/settings/api).

1. **Backend**

   ```bash
   cd Backend
   cp .env.example .env            # set TMDB_API_KEY
   docker compose up --build -d    # Swagger UI: http://localhost:8080/swagger-ui.html
   ```

2. **iOS app**

   ```bash
   cp Mobile/iosApp/Configuration/Secrets.example.xcconfig Mobile/iosApp/Configuration/Secrets.xcconfig   # set TMDB_ACCESS_TOKEN
   open Mobile/iosApp/Movies.xcodeproj    # run the "Movies" scheme on an iPhone simulator
   ```

The app runs without the backend; it falls back to TMDB directly. Secret files (`.env`, `Secrets.xcconfig`) are gitignored. Only their `.example` templates are committed.

## Repository layout

```
Backend/        Spring Boot service (standalone Gradle build, Dockerfile, compose.yaml, OpenAPI contract)
Mobile/         Kotlin Multiplatform build: shared/ core + iosApp/ (androidApp/ later)
Postman/        API collection and local environment
Documentation/  PRD, architecture, implementation plan, designs
Scripts/        Helper scripts (app icon rendering, demo data for snapshots)
```
