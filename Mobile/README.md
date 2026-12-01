# Movies — Mobile

A SwiftUI iOS app built on a shared Kotlin Multiplatform core (`shared/`) that contains the domain, data layer and MVI stores. An Android app in Jetpack Compose will reuse the same core.

> Work in progress (milestones M2–M5). Planned sections:

## Build & run

Prerequisites (Xcode, JDK), `Secrets.xcconfig` setup, opening `iosApp/Movies.xcodeproj`, and running on a simulator.

## Architecture

The MVI stores, Clean Architecture layers, the failover chain between data sources (backend → TMDB → cache), local-first favorites with sync, and the diagram.

## Key technical decisions

KMP + SKIE, Ktor, SQLDelight, the custom poster cache with a 1-day expiry, and the zoom transitions. Each one with its reasoning.

## Testing

Shared unit tests (reducers, stores, mappers, repositories, failover) and iOS tests (Swift Testing + UI smoke test).

## Limitations & future improvements

What isn't implemented and what we would do with more time.
