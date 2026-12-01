# Movies

A native mobile app for browsing the latest movies, filtering them by category (Now Playing, Upcoming, Top Rated) and saving favorites. It is backed by a small Spring Boot service and works offline.

| Part | Stack | Docs |
|---|---|---|
| iOS app | SwiftUI (iOS 18+) over a shared Kotlin Multiplatform core (MVI + Clean Architecture) | [Mobile/README.md](Mobile/README.md) |
| Backend | Kotlin, Spring Boot, PostgreSQL, Docker Compose, OpenAPI | [Backend/README.md](Backend/README.md) |
| API collection | Postman | [Postman/](Postman/) |
| Product & design | PRD, implementation plan, designs | [Documentation/](Documentation/) |

Movie data comes from [The Movie Database (TMDB)](https://developer.themoviedb.org/docs).

## Repository layout

```
Backend/        Spring Boot service (standalone Gradle build, Dockerfile, compose.yaml)
Mobile/         Kotlin Multiplatform build: shared/ core + iosApp/ (androidApp/ later)
Postman/        API collection and local environment
Documentation/  PRD, architecture & implementation plan, designs
```

## Quick start

> Filled in as the parts land. Each part's README holds full instructions.

1. **Backend:** `cd Backend && cp .env.example .env`, add your TMDB key, then `docker compose up --build`.
2. **iOS app:** copy `Mobile/iosApp/Secrets.example.xcconfig` to `Secrets.xcconfig`, add your TMDB token, open `Mobile/iosApp/Movies.xcodeproj` and run.

## Status

Under active development. See the [implementation plan](Documentation/IMPLEMENTATION_PLAN.md) for milestones.
