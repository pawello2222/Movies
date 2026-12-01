import Shared
import SwiftUI

/// Renders a `MovieListState`: the category filter, then a poster grid or a full-screen state. The filter scrolls
/// with the content (nothing ever slides underneath it). Holds no logic; every action is sent back as an intent.
struct MovieListContent: View {
    let state: MovieListState
    let transition: Namespace.ID
    let send: @MainActor (MovieListIntent) -> Void
    let onRefresh: @MainActor () async -> Void
    let onOpenFavorites: @MainActor () -> Void

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @State private var position = ScrollPosition(edge: .top)
    @State private var visibleHeight: CGFloat = 0

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                CategoryPicker(selection: state.category) { send(MovieListIntentSelectCategory(category: $0)) }
                content
                    .animation(Theme.Motion.categorySwitch, value: state.category)
                    .animation(Theme.Motion.itemsAppear, value: state.items.count)
            }
        }
        .scrollPosition($position)
        .onScrollGeometryChange(for: CGFloat.self) {
            $0.containerSize.height
        } action: { _, height in
            visibleHeight = height
        }
        .onChange(of: state.category) { position.scrollTo(edge: .top) }
        .refreshable { await onRefresh() }
        .softTopScrollEdge()
    }

    // MARK: - Content

    @ViewBuilder
    private var content: some View {
        switch onEnum(of: state.status) {
        case .loadingFirstPage:
            skeletonGrid
        case .firstPageFailed(let failure):
            fullScreen { errorState(failure.error) }
        default:
            if state.isEmpty {
                fullScreen { emptyState }
            } else {
                loadedContent
            }
        }
    }

    private var loadedContent: some View {
        VStack(spacing: Theme.Spacing.gridRowGap) {
            if state.isShowingCachedContent, !state.isOffline {
                AppInlineErrorCard(
                    title: .cachedNoticeTitle,
                    message: .cachedNoticeMessage,
                    systemImage: "clock.arrow.circlepath",
                    action: .init(title: .actionRetry) { send(MovieListIntentRetry.shared) }
                )
            }
            LazyVGrid(columns: columns, spacing: Theme.Spacing.gridRowGap) {
                items
            }
            footer
        }
        .padding(.horizontal, Theme.Spacing.screenMargin)
        .padding(.top, Theme.Spacing.s)
        .padding(.bottom, Theme.Spacing.xxl)
    }

    private var skeletonGrid: some View {
        LazyVGrid(columns: columns, spacing: Theme.Spacing.gridRowGap) {
            ForEach(0..<Theme.Placeholder.gridCardCount, id: \.self) { _ in MovieCardSkeleton() }
        }
        .padding(.horizontal, Theme.Spacing.screenMargin)
        .padding(.top, Theme.Spacing.s)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(.loadingMovies))
    }

    private var columns: [GridItem] {
        let count = dynamicTypeSize.isAccessibilitySize ? 1 : 2
        let item = GridItem(.flexible(), spacing: Theme.Spacing.gridColumnGap, alignment: .top)
        return Array(repeating: item, count: count)
    }

    // MARK: - Items

    private var items: some View {
        ForEach(Array(state.items.enumerated()), id: \.element.movie.id) { index, item in
            NavigationLink(value: MovieRoute(movieId: item.movie.id)) {
                MovieCard(item: item) { toggleFavorite(item) }
                    .matchedTransitionSource(id: item.movie.id, in: transition)
            }
            .buttonStyle(.plain)
            .transition(.opacity)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(
                Text(
                    verbatim: item.movie.accessibilitySummary(
                        isUnreleased: item.isUnreleased,
                        isFavorite: item.isFavorite
                    )
                )
            )
            .accessibilityAddTraits(.isButton)
            .accessibilityAction(named: Text(item.isFavorite ? .favoriteRemove : .favoriteAdd)) {
                toggleFavorite(item)
            }
            .onAppear {
                if index >= state.items.count - Theme.pagingPrefetchDistance {
                    send(MovieListIntentLoadNextPage.shared)
                }
            }
        }
    }

    private func toggleFavorite(_ item: MovieListItem) {
        send(MovieListIntentToggleFavorite(movieId: item.movie.id))
    }

    @ViewBuilder
    private var footer: some View {
        switch onEnum(of: state.status) {
        case .loadingNextPage:
            ProgressView()
                .frame(maxWidth: .infinity)
                .padding(.vertical, Theme.Spacing.l)
                .accessibilityLabel(Text(.pagingLoading))
        case .nextPageFailed(let failure):
            AppInlineErrorCard(
                title: .pagingErrorTitle,
                message: failure.error.shortMessage,
                action: .init(title: .actionRetry) { send(MovieListIntentRetry.shared) }
            )
        default:
            EmptyView()
        }
    }

    // MARK: - Full-screen states

    /// Centres a state in most of the visible height while staying scrollable (large text, landscape, refresh).
    private func fullScreen(@ViewBuilder _ content: () -> some View) -> some View {
        content()
            .frame(maxWidth: .infinity, minHeight: visibleHeight * Theme.fullScreenStateHeightRatio)
            .padding(.horizontal, Theme.Spacing.screenMargin)
    }

    @ViewBuilder
    private func errorState(_ error: DataError) -> some View {
        if state.isOffline {
            AppStateView(
                systemImage: "wifi.slash",
                title: .offlineEmptyTitle,
                message: .offlineEmptyMessage,
                primary: .init(title: .actionTryAgain) { send(MovieListIntentRetry.shared) },
                secondary: .init(title: .actionOpenFavorites, perform: onOpenFavorites)
            )
        } else {
            AppStateView(
                systemImage: "exclamationmark.triangle",
                title: .moviesErrorTitle,
                message: error.message,
                primary: .init(title: .actionTryAgain) { send(MovieListIntentRetry.shared) }
            )
        }
    }

    private var emptyState: some View {
        let isNowPlaying = state.category == .nowPlaying
        return AppStateView(
            systemImage: "film.stack",
            title: state.category.emptyTitle,
            message: .moviesEmptyMessage,
            primary: isNowPlaying
                ? .init(title: .actionTryAgain) { send(MovieListIntentRefresh.shared) }
                : .init(title: .actionShowNowPlaying) { send(MovieListIntentSelectCategory(category: .nowPlaying)) },
            secondary: isNowPlaying ? nil : .init(title: .actionTryAgain) { send(MovieListIntentRefresh.shared) }
        )
    }
}
