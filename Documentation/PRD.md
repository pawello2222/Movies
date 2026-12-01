# Movies — Product Requirements

> A native mobile app for browsing the latest movies, filtering them by category, and keeping a personal list of favorites, backed by a small REST service.
> Status: pre-dev · Platform: iOS (SwiftUI) first, Android (Jetpack Compose) next · Shared logic: Kotlin Multiplatform · Backend: Kotlin + Spring Boot · Updated: 2026-12

## Problem

People want a fast, focused way to see what's in cinemas, what's coming soon, and what's rated best, and to remember the movies they care about. General-purpose movie sites are heavy, need a connection, and lose your list when you're offline. This app does a few things very well, and it keeps working when the network or its own backend doesn't.

## Users

- **Primary:** casual moviegoers checking what to watch next on their phone.
- **Secondary:** film fans keeping a shortlist of upcoming and top-rated titles.
- **Jobs-to-be-done:**
  - "When I'm deciding what to see, I want to browse now-playing movies with posters, so I can pick one quickly."
  - "When I hear about an upcoming film, I want to save it, so I can find it again later, even offline."
  - "When I'm on a bad connection, I want to still see what I've already browsed and saved, so the app never feels broken."

## Principles

- **Quality over features.** Every shipped screen is polished, accessible and tested. Unfinished work is cut, not shipped half-done.
- **Never a dead end.** Every screen handles loading, empty, error and offline states clearly and lets the user recover.
- **Resilient by design.** The app never hard-depends on its backend. It degrades gracefully: backend → TMDB directly → local cache, with a clear but non-blocking indication.
- **Local-first favorites.** Favorites belong to the user's device first and are never lost because a server is unreachable.
- **Native feel.** Follows the Human Interface Guidelines on iOS and Material Design on Android, using the latest stable SDKs and idiomatic Swift and Kotlin.
- **Swappable seams.** Data sources, storage and platform services sit behind interfaces, so they can be replaced and tested in isolation (SOLID).

## Scope

### Mobile app

- **Movie list:** latest movies with poster and title, filtered by Upcoming, Top Rated and Now Playing, with infinite scrolling (the next page loads as the user nears the end).
- **Poster caching:** poster images are cached on device with a 1-day expiry to reduce network use.
- **Movie details:** tapping a movie opens a details screen with poster, description, release year and rating, using a smooth animated transition from the list.
- **Trailer:** a Play button on the details screen plays the movie's trailer when one exists.
- **Favorites:** a separate tab lists saved movies. Movies can be added or removed from both the list and the details screen. Favorites are persisted locally and survive restarts.
- **States & offline:** loading, empty and error states on every screen. A clear offline experience. Cached content and favorites stay available, with a non-blocking degraded-state indicator.
- **Data-source fallback:** if the backend is incomplete or unavailable, the app talks to the TMDB API directly and stays fully functional.

### Backend service

- **Movies by category:** list movies for Upcoming, Top Rated and Now Playing, reshaped into the service's own DTOs (proxying TMDB).
- **Movie details:** fetch one movie by ID, returning 404 for unknown IDs.
- **Favorites:** add, remove and list a user's favorite movies, persisted in PostgreSQL. Adding an existing favorite is idempotent or answered with 409.
- **API quality:** correct HTTP status codes, input validation (400 for invalid input, 404 for missing resources), a versioned API, and cached TMDB responses.
- **Documentation:** live Swagger / OpenAPI docs served by the running service.
- **Configuration:** the TMDB API key comes from configuration or an environment variable and is never hardcoded.
- **Runtime:** the service and the database run together via Docker Compose.

### Engineering requirements

- **Architecture:** MVI + Clean Architecture on mobile. Shared Kotlin Multiplatform module for domain, data and per-screen state stores. Native UI per platform.
- **Async UI state:** network-backed screens model loading, loaded, empty and error explicitly.
- **Testing:** unit tests for critical mobile components (stores, mappers, repositories). Backend tests for the web layer and favorites persistence.
- **Documentation:**
  - mobile README: architecture, key decisions and why, limitations, future improvements
  - backend README: running via Docker, where Swagger UI is served, design decisions
  - an architecture diagram covering components and data flow
- **API collection:** a Postman collection with a happy-path scenario and at least one error scenario.
- **Out of the box:** clear build and run steps. The app compiles and runs on a recent simulator or device, and the backend starts with one Docker Compose command.

### Non-goals

- User accounts, sign-in, or syncing favorites across devices (a user is identified anonymously per device).
- Search, reviews, ratings submitted by users, social features.
- Streaming full movies, ticket booking, showtimes.
- A large backend: no admin tools, no business logic beyond proxying, reshaping and favorites.
- Macro-benchmarks.

## Success

- The app builds and runs from a clean checkout following only the README.
- Every screen behaves correctly with the backend down, TMDB down, or no network at all.
- Favorites are never lost across restarts or connectivity changes.
- Scrolling stays smooth during infinite loading, and posters don't re-download within a day.
- The backend's OpenAPI docs and Postman collection fully describe and exercise the API.

## Monetization

None. Not a commercial product in v1.

## Roadmap (living)

- **Near-term:** iOS app on the shared KMP module, the Spring Boot backend, and documentation.
- **Medium-term:** Android app in Jetpack Compose reusing the shared module.
- **Long-term:** richer offline caching of lists and details, search.

## Decisions & open questions (living)

- **Decided:**
  - Requirements take precedence over house iOS conventions where they conflict.
  - Kotlin Multiplatform holds the domain, data and MVI stores. SwiftUI and Compose are thin UIs over them.
  - SQLDelight for on-device persistence.
  - Ktor client in the shared module. The backend uses Spring Boot only (no Ktor, Quarkus, Node.js or Python).
  - The backend has its own DTOs and doesn't share code with the mobile module.
  - Monorepo hosted on GitHub. Bundle ID `com.tersacore.movies`. Brand name "Movies" (for now).
  - Minimum iOS 18, built with the latest Xcode / iOS SDK.
  - The repo is self-sufficient: no external shared packages and no appearance customization (accents, fonts, icons).
  - REST API is versioned under `/api/v1`.
  - Favorites are local-first: the device is the source of truth and the backend keeps a synced copy. The catalog is the reverse: the remote is the source of truth and the device caches it.
  - The TMDB token and backend URL come from a gitignored `Secrets.xcconfig`, with a committed example file.
  - A small, deliberate set of third-party dependencies.
- **Open:**
  - Final brand name.
