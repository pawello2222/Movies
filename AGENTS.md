# Movies — Project Instructions

Source of truth for product: `Documentation/PRD.md`. Architecture: `Documentation/ARCHITECTURE.md`. Naming and folder layout: `Documentation/CONVENTIONS.md`. Build plan: `Documentation/IMPLEMENTATION_PLAN.md`. Designs and tokens: `Documentation/Design/`.

This repository is self-contained: it depends on no external shared packages. Where these instructions and the PRD's requirements disagree, the requirements win.

## Product

"Movies" (bundle ID `com.tersacore.movies`) lets users browse the latest movies by category, see details and trailers, and keep favorites, with offline support. iOS (SwiftUI) comes first and Android (Compose) follows. Both sit on a shared Kotlin Multiplatform core and talk to a Spring Boot backend.

## Layout

- `Backend/`: Spring Boot (Kotlin), standalone Gradle build, Docker Compose with PostgreSQL, Postman collection in `Backend/postman/`.
- `Mobile/shared/`: KMP module with domain (models, use cases), data (Ktor, SQLDelight), MVI stores and the `MoviesContainer` composition root.
- `Mobile/iosApp/`: SwiftUI app, a thin UI over the shared stores via SKIE.
- `Documentation/`.

## Engineering rules

- **Architecture:** MVI + Clean Architecture. Views send intents and render immutable state. Reducers are pure. No networking or persistence in views. Dependencies are passed in through constructors at composition roots. No singletons or global mutable state.
- **Swift:** Swift 6 with strict concurrency set to complete, MainActor default isolation, and clean compiles with no warnings. No force-unwraps, `try!`, unhandled `try?`, or `print`. All user-facing copy goes through `Localizable.xcstrings` with semantic snake_case keys. Use design tokens, never hardcoded spacing, colors or fonts. Keep `body` small and decompose past ~150 lines.
- **Kotlin:** idiomatic and immutable by default. Preserve coroutine cancellation and inject dispatchers. No `!!` outside known-safe boundaries. Surface errors as typed values (`DataError`) and never swallow them.
- **Backend:** RFC 9457 Problem Details for errors, validation at the edge, config from the environment (never hardcode keys).
- **Dependencies:** keep them minimal and pinned in version catalogs. Get approval before adding a new one.
- **Hacks or workarounds:** surface the trade-off for sign-off first.
- **Tests:** write them alongside the code. Reducers, stores, mappers, repositories and sync are covered in shared tests; the web layer and persistence are covered in backend tests.

## Build & Test

```bash
# Backend (Docker must be running for Testcontainers)
cd Backend && ./gradlew build
cd Backend && docker compose up --build -d          # needs Backend/.env (TMDB_API_KEY)
cd Backend && ./gradlew test --tests '*OpenApiContractTest' -PupdateOpenApi   # regenerate openapi.yaml

# Shared KMP module
cd Mobile && ./gradlew :shared:jvmTest :shared:iosSimulatorArm64Test :shared:ktlintCheck

# iOS app (Gradle builds the shared framework as a build phase)
cd Mobile/iosApp && xcodebuild -project Movies.xcodeproj -scheme Movies -destination 'platform=iOS Simulator,name=iPhone 18 Pro' build
cd Mobile/iosApp && xcodebuild -project Movies.xcodeproj -scheme Movies -destination 'platform=iOS Simulator,name=iPhone 18 Pro' test
cd Mobile/iosApp && xcrun swift-format lint -r Movies MoviesTests
```

Snapshot references (`Mobile/iosApp/SnapshotReferences`) are recorded on iPhone 18 Pro / iOS 27.2. Re-record only on
an intentional UI change (delete the PNG, run tests twice) and review the image diff before committing.

Targets: `Movies` (app), `MoviesTests` (Swift Testing). Secrets live in `Backend/.env` and `Mobile/iosApp/Configuration/Secrets.xcconfig`. Both are gitignored; never read, print or commit them. Only the `.example` templates are tracked.

## Commits

Use conventional commits, `type(scope): subject`. Scopes:
- `backend`, `shared`, `ios`, `android`, `ds` (design system)
- `docs`, `ci`, `tools`
