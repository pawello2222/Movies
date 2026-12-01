# Movies — Mobile

A native SwiftUI iOS app on a shared Kotlin Multiplatform core. It shows the latest movies by category, opens details with a trailer, and keeps favorites that work offline. An Android app in Jetpack Compose will reuse the same core.

| | |
|---|---|
| UI | SwiftUI, iOS 18+, built with Xcode 27 (Liquid Glass on iOS 26+) |
| Shared core | Kotlin 2.4 Multiplatform: domain, data and MVI stores |
| Networking | Ktor client (Darwin engine) with kotlinx.serialization |
| Persistence | SQLDelight |
| Swift ↔ Kotlin | SKIE (Flows → `AsyncSequence`, sealed types → Swift enums) |
| Tests | 156 shared tests (JVM + iOS simulator), 20 Swift Testing unit tests, 37 screen snapshots |

## Build & run

### Prerequisites

- **Xcode 27** or newer, with an iOS simulator runtime.
- **A JDK 17+** on the `PATH`, used by Gradle to build the Kotlin framework. The first build also downloads the Kotlin/Native toolchain (a few minutes).
- Optional: **Docker** to run the [backend](../Backend/README.md).
- Optional: a **TMDB API Read Access Token** (v4) from [TMDB settings → API](https://www.themoviedb.org/settings/api) for the direct-TMDB fallback.

### Steps

```bash
cp Mobile/iosApp/Configuration/Secrets.example.xcconfig Mobile/iosApp/Configuration/Secrets.xcconfig
# set TMDB_ACCESS_TOKEN (and BACKEND_BASE_URL if not http://localhost:8080)
open Mobile/iosApp/Movies.xcodeproj
```

Choose the **Movies** scheme and an iPhone simulator, then press Run. A "Compile Kotlin Framework" build phase runs Gradle (`:shared:embedAndSignAppleFrameworkForXcode`), so there is nothing else to install or open.

`Secrets.xcconfig` is gitignored, and the app builds without it. What you configure decides where data comes from:

| Configured | Data source | Indicator |
|---|---|---|
| Backend URL + TMDB token (recommended) | Backend first, falling back to TMDB directly | Limited-mode button (bolt icon) in the toolbar while on the fallback |
| Backend URL only | Backend | Errors with retry when it's down; cached content stays |
| TMDB token only | TMDB directly; favorites stay on device | None (TMDB is the intended source) |
| Neither | Cache and favorites only | Setup message on the Movies tab |

From the command line:

```bash
cd Mobile/iosApp
xcodebuild -project Movies.xcodeproj -scheme Movies -destination 'platform=iOS Simulator,name=iPhone 18 Pro' build
```

The simulator reaches a backend on the Mac at `http://localhost:8080`. Plain HTTP is allowed for local hosts only (`NSAllowsLocalNetworking`).

## Architecture

See [Documentation/ARCHITECTURE.md](../Documentation/ARCHITECTURE.md) for diagrams of the components, the MVI loop, the list-loading sequence and favorites sync. In short:

```
SwiftUI screen ──intents──▶ ViewModel (ObservableStore) ──▶ MVI store ──▶ use cases ──▶ repositories
      ▲                                                          │               ├─▶ local data sources (SQLDelight)
      └──────────── state (StateFlow → AsyncSequence) ◀──────────┘               └─▶ FailoverMovieRemoteDataSource
                                                                                       ├─ backend (primary)
                                                                                       └─ TMDB (fallback)
```

```
Mobile/
├── shared/src/commonMain/kotlin/com/tersacore/movies/
│   ├── domain/        models, errors, repository interfaces, service ports (Clock, ConnectivityMonitor, ErrorReporter), use cases
│   ├── data/          remote (backend, tmdb, failover, circuit breaker), local (SQLDelight), repository, sync
│   ├── presentation/  one package per screen (state, intent, mutation, reducer, store), MVI core, preview fixtures
│   ├── platform/      AppConfig, SystemClock, PushConnectivityMonitor
│   └── MoviesContainer.kt   composition root
└── iosApp/Movies/
    ├── App/           MoviesApp, AppRootView, DI container, navigation, app status, logging
    ├── Data/          PosterImageLoader (+ disk cache, downsampler), NetworkMonitor
    ├── Features/      MovieList, MovieDetails (with trailer player), Favorites: screen, content, ViewModel, components
    ├── Presentation/  ObservableStore, design system (components, modifiers, styles), theme tokens, formatting
    └── Resources/     Localizable.xcstrings, Assets (icon, colors)
```

[Documentation/CONVENTIONS.md](../Documentation/CONVENTIONS.md) explains the naming rules and the full folder layout.

## Key technical decisions

- **KMP for everything below the UI.** Domain, data, caching, sync and the MVI stores are written once in Kotlin, with a test suite that runs on the JVM and on the iOS simulator. Android only needs Compose screens. SwiftUI stays fully native, so the app follows the HIG and doesn't look cross-platform.
- **MVI on top of use cases.** Each screen has one immutable state, sealed intents and internal mutations, so every transition is a pure function that's easy to test. Stores call use cases only; business rules such as cache freshness, add-or-remove on toggle, release status, app health and "Check Again" live in the domain layer, which depends on nothing (the clock, connectivity and error reporting are ports the host provides). Stores use composition (`StoreCore`) rather than a generic base class, which gives Swift concrete types such as `SkieSwiftStateFlow<MovieListState>`.
- **SKIE for interop.** It turns Kotlin Flows into Swift `AsyncSequence`s and sealed hierarchies into exhaustive Swift enums (`onEnum(of:)`). Without it, the Swift side would need hand-written wrappers and callback bridges.
- **`ObservableStore`, a small bridge.** Each feature's ViewModel (`MovieListViewModel`, …) is this generic `@Observable` class over a Kotlin store: it mirrors the store's state, is observed from `.task`, starts the store lazily and closes it in an `isolated deinit`. `LazyViewModel` creates it once per screen, so re-rendering a parent never builds a throwaway store, and screens receive narrow factories rather than the whole container. Views never touch Kotlin coroutines.
- **The backend is optional (failover + circuit breaker).** `FailoverMovieRemoteDataSource` tries the backend and falls back to TMDB on any error. Only infrastructure errors trip the breaker; a 404 doesn't. While the breaker is open, requests go straight to TMDB, and "Check Again" probes the backend. The data source is an interface, so the source can be swapped by configuration.
- **Offline-first catalog, rendered from the database.** Pages are cached per category in SQLDelight, and the list store observes that cache instead of stitching network pages into its state. A cached list shows immediately and is revalidated when older than an hour: every page already loaded is fetched again and swapped in one transaction, so the list never shrinks under a scrolling user. If the refresh fails, the cached list stays with the reason attached. Stores retry failed loads when the device comes back online and re-check freshness when the app returns to the foreground. Details render at once from the cached snapshot, and only the trailer and extras need the network.
- **Local-first favorites with an outbox.** The device is the source of truth, so favorites work with no backend at all. Changes sync to the backend, where 409 on add and 404 on delete count as success, which makes sync idempotent. Only definitive answers end a change: anything else (an outage, 401, 429) keeps it pending, and a deleted favorite is never re-adopted from the server. A pull repairs a backend that lost its data.
- **A custom poster loader instead of Kingfisher or Nuke.** The 1-day expiry is a hard requirement, and TMDB's year-long cache headers make `URLCache` unsuitable. A poster younger than a day never touches the network; an older one is downloaded again, and the stored copy is kept as a fallback so cached lists and favorites keep their posters offline. `PosterImageLoader`, `PosterDiskCache` and `ImageDownsampler` give memory and disk tiers, downsampling, shared and cancellable downloads, with full test coverage and no dependency.
- **Errors are never swallowed.** Expected failures are typed `DataError` values rendered as state, each with a way to recover. Unexpected exceptions become an error state instead of a stuck skeleton, and failed writes and sync passes go to an injected `ErrorReporter`, logged with `os.Logger` on iOS.
- **Native transitions and chrome.** The zoom transition is iOS 18's `matchedTransitionSource` + `.navigationTransition(.zoom)`. iOS 26+ gets Liquid Glass, with materials on older versions. Dynamic Type, VoiceOver labels and Reduce Motion are respected.
- **Few dependencies.** Ktor, kotlinx (coroutines, serialization), SQLDelight and SKIE in the shared module, plus Turbine for tests. The Swift app has no third-party dependencies; its tests use swift-snapshot-testing.

## Testing

```bash
cd Mobile
./gradlew :shared:jvmTest :shared:iosSimulatorArm64Test     # 156 tests, each target
./gradlew :shared:ktlintCheck                                # formatting, 120 columns
```

```bash
cd Mobile/iosApp
xcodebuild -project Movies.xcodeproj -scheme Movies -destination 'platform=iOS Simulator,name=iPhone 18 Pro' test
xcrun swift-format lint -r Movies MoviesTests                # formatting, config in .swift-format
```

### Snapshot tests

`MoviesTests/Snapshots` renders every screen state with
[swift-snapshot-testing](https://github.com/pointfreeco/swift-snapshot-testing), a test-only dependency:
- every list, details and favorites state in light and dark mode
- the five screens whose layout changes most with text size, also at an accessibility text size

The states come from the shared `PreviewFixtures`, built from **real demo data**: 10 movies with posters and one
movie's full details, recorded from TMDB through the backend into `MoviesTests/Fixtures` (about 0.5 MB). Animations are
off while rendering, and the test scheme pins the `en_US` locale, so every run is deterministic. The reference images
are in [`iosApp/SnapshotReferences`](iosApp/SnapshotReferences), at 2x and about 30 MB.

- References depend on the simulator OS. Record and verify on **iPhone 18 Pro, iOS 27.2**; other runtimes render
  slightly differently. CI skips them; the manual "iOS snapshots" workflow runs them.
- To re-record a screen, delete its PNG and run the tests twice. The first run records it (and fails); the second
  compares against it.
- To refresh the demo data, run the backend and `python3 Scripts/record-demo-fixtures.py`, then re-record every
  snapshot. Upcoming release dates are moved five years ahead so "Coming …" labels stay stable.

| Area | What's covered |
|---|---|
| Reducers & stores | Paging (dedupe, end of list, next-page failure and retry), cache-then-network, fresh-cache skip, refresh, category switch, favorites, details snapshot and retry, app health |
| Mappers | TMDB and backend DTOs → domain, missing and null fields, trailer selection, page cap |
| Clients | Ktor `MockEngine`: request building, status → `DataError`, malformed or non-JSON bodies, transport failures, idempotent favorite writes |
| Failover | Fallback, circuit open and cool-down, recovery, 404 not tripping, offline fail-fast |
| Persistence & sync | In-memory SQLDelight on JVM and iOS: cache ordering and pruning, outbox push, pending deletes, rejected adds, pull merge and repair |
| iOS | Poster cache: memory/disk hits, 1-day revalidation, stale copy served when offline, shared and cancelled downloads, non-image responses never cached, downsampling, 30-day retention sweep; formatting; accessibility summaries; error copy mapping |
| Screens | Snapshot of every state: loading, loaded, upcoming, paging error, stale cache, empty, error, offline, limited mode, details, favorites |

## Data attribution and licenses

Movie data and images come from [TMDB](https://www.themoviedb.org). The required attribution ("This product uses
the TMDB API but is not endorsed or certified by TMDB") and the open-source licenses of the libraries in the shared
framework are in the app's page in the iOS Settings app (`Resources/Support/Settings.bundle`).

## Limitations

- **TMDB token in the app.** The direct fallback needs a TMDB token inside the app binary, where it can be extracted. Use a read-only v4 token.
- **No accounts.** Favorites are tied to an anonymous per-install ID and don't sync between devices.
- **English UI.** The UI copy is in a string catalog, ready for translation. TMDB content follows the device language and region (for example `pl-PL`), falling back to `en-US`.
- **iPhone only.** It works in portrait and landscape, but there's no dedicated iPad layout.
- **No XCUITest flows.** Screens are covered by snapshots and logic by unit tests; end-to-end flows were checked by hand on iOS 27.2 and 18.5.
- **No search, cast or reviews.** These are outside this scope.
- **Android isn't built yet.** The shared module targets iOS and the JVM; the Android target arrives with the Compose app.

## With more time

- **Android app:** add the Android target and a Material 3 Compose UI on the same stores.
- **UI tests:** a fixture data source behind a launch argument and XCUITest smoke flows.
- **Move TMDB traffic to the backend:** protect it with App Attest and stop shipping a TMDB token.
- **Accounts:** server-authoritative favorites with a local cache and conflict handling across devices.
- **Smarter caching:** background refresh, poster prefetching while scrolling, and cache size limits.
- **iPad and localization:** iPad layouts with a split view, and more UI languages.
- **Snapshots in CI:** run the screen snapshots on every push once a pinned simulator runtime is available on hosted runners.
