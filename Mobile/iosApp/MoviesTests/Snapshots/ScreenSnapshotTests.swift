import Shared
import SnapshotTesting
import SwiftUI
import Testing

@testable import Movies

/// Every screen state from the shared `PreviewFixtures`, built from the recorded demo movies, in light and dark; the five screens whose layout changes most
/// with text size are also recorded at an accessibility text size (kept to those to limit reference image size).
/// Run once with missing references to record them; later runs compare.
@MainActor
@Suite(.serialized, .snapshots(record: .missing))
struct ScreenSnapshotTests {
    private let fixtures = DemoFixtures.preview

    // MARK: - Movie list

    @Test(arguments: SnapshotVariant.colorSchemes)
    func movieListLoading(_ variant: SnapshotVariant) {
        assertScreenSnapshot(ListScreen(state: fixtures.listLoading()), named: "list-loading", variant: variant)
    }

    @Test(arguments: SnapshotVariant.allCases)
    func movieListLoaded(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listLoaded()),
            named: "list-loaded",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func movieListUpcoming(_ variant: SnapshotVariant) {
        assertScreenSnapshot(ListScreen(state: fixtures.listUpcoming()), named: "list-upcoming", variant: variant)
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func movieListPagingError(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listNextPageFailed(), scrolledToBottom: true),
            named: "list-paging-error",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func movieListCachedContent(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listShowingCachedContent(isOffline: false)),
            named: "list-cached",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.allCases)
    func movieListEmpty(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listEmpty(category: .upcoming)),
            named: "list-empty",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.allCases)
    func movieListError(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listFailed(error: DataErrorTimeout.shared, isOffline: false)),
            named: "list-error",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func movieListOfflineNothingCached(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listFailed(error: DataErrorNetwork.shared, isOffline: true), health: .offline),
            named: "list-offline-empty",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func movieListOfflineWithCache(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listShowingCachedContent(isOffline: true), health: .offline),
            named: "list-offline-cached",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func movieListLimitedMode(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            ListScreen(state: fixtures.listLoaded(), health: .limited),
            named: "list-limited",
            variant: variant
        )
    }

    // MARK: - Details

    @Test(arguments: SnapshotVariant.colorSchemes)
    func detailsLoading(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            DetailsScreen(state: fixtures.detailsLoading()),
            named: "details-loading",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.allCases)
    func detailsLoaded(_ variant: SnapshotVariant) {
        assertScreenSnapshot(DetailsScreen(state: fixtures.detailsLoaded()), named: "details-loaded", variant: variant)
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func detailsFailed(_ variant: SnapshotVariant) {
        assertScreenSnapshot(DetailsScreen(state: fixtures.detailsFailed()), named: "details-failed", variant: variant)
    }

    // MARK: - Favorites

    @Test(arguments: SnapshotVariant.allCases)
    func favoritesList(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            FavoritesScreenFixture(state: fixtures.favoritesList()),
            named: "favorites-list",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func favoritesError(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            FavoritesScreenFixture(state: fixtures.favoritesFailed()),
            named: "favorites-error",
            variant: variant
        )
    }

    @Test(arguments: SnapshotVariant.colorSchemes)
    func favoritesEmpty(_ variant: SnapshotVariant) {
        assertScreenSnapshot(
            FavoritesScreenFixture(state: fixtures.favoritesEmpty()),
            named: "favorites-empty",
            variant: variant
        )
    }
}

// MARK: - Screen wrappers

/// The Movies tab chrome (navigation, Limited chip, offline capsule) around `MovieListContent`.
private struct ListScreen: View {
    let state: MovieListState
    var health: AppHealth = .normal
    var scrolledToBottom = false

    @Namespace private var transition

    var body: some View {
        NavigationStack {
            MovieListContent(
                state: state,
                transition: transition,
                send: { _ in },
                onRefresh: {},
                onOpenFavorites: {}
            )
            .defaultScrollAnchor(scrolledToBottom ? .bottom : .top)
            .navigationTitle(Text(.tabMovies))
            .toolbar {
                if health == .limited {
                    ToolbarItem(placement: .topBarTrailing) { LimitedModeChip {} }
                }
            }
        }
        .offlineIndicator(health: health)
    }
}

private struct DetailsScreen: View {
    let state: MovieDetailsState

    var body: some View {
        NavigationStack {
            if let movie = state.displayedMovie {
                MovieDetailsContent(movie: movie, state: state, onPlayTrailer: {}, onRetry: {})
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .topBarTrailing) { FavoriteButton(isFavorite: state.isFavorite) {} }
                    }
            }
        }
    }
}

private struct FavoritesScreenFixture: View {
    let state: FavoritesState

    @Namespace private var transition

    var body: some View {
        NavigationStack {
            Group {
                switch onEnum(of: state.status) {
                case .loading:
                    Color.clear
                case .failed(let failure):
                    AppStateView(
                        systemImage: "exclamationmark.triangle",
                        title: .favoritesErrorTitle,
                        message: failure.error.message,
                        primary: .init(title: .actionTryAgain) {}
                    )
                case .loaded(let loaded):
                    if loaded.isEmpty {
                        AppStateView(
                            systemImage: "heart",
                            title: .favoritesEmptyTitle,
                            message: .favoritesEmptyMessage,
                            primary: .init(title: .actionBrowseMovies) {}
                        )
                    } else {
                        FavoritesList(favorites: loaded.items, transition: transition) { _ in }
                    }
                }
            }
            .navigationTitle(Text(.tabFavorites))
        }
    }
}
