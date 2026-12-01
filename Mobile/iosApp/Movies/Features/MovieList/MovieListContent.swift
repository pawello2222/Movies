import Shared
import SwiftUI

/// Renders a `MovieListState`. Stateless apart from layout; all behaviour is sent back as intents.
struct MovieListContent: View {
    let state: MovieListState
    let health: AppHealth
    let transition: Namespace.ID
    let send: @MainActor (MovieListIntent) -> Void
    let onOpenFavorites: @MainActor () -> Void

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    var body: some View {
        ScrollView {
            LazyVGrid(columns: columns, spacing: Theme.Spacing.gridRowGap, pinnedViews: .sectionHeaders) {
                Section {
                    content
                } header: {
                    CategoryPicker(selection: state.category) { send(MovieListIntentSelectCategory(category: $0)) }
                }
            }
            .padding(.horizontal, Theme.Spacing.screenMargin)
            .padding(.bottom, Theme.Spacing.xxl)
            .animation(Theme.Motion.categorySwitch, value: state.category)
        }
        .id(state.category)
        .transition(.opacity)
        .scrollDisabled(isFullScreenState)
    }

    private var columns: [GridItem] {
        let count = dynamicTypeSize.isAccessibilitySize ? 1 : 2
        return Array(repeating: GridItem(.flexible(), spacing: Theme.Spacing.gridColumnGap, alignment: .top), count: count)
    }

    private var isFullScreenState: Bool {
        switch onEnum(of: state.status) {
        case .firstPageFailed: true
        default: state.isEmpty
        }
    }

    @ViewBuilder
    private var content: some View {
        switch onEnum(of: state.status) {
        case .loadingFirstPage:
            ForEach(0..<6, id: \.self) { _ in MovieCardSkeleton() }
        case .firstPageFailed(let failure):
            fullScreen { errorState(failure.error) }
        default:
            if state.isEmpty {
                fullScreen { emptyState }
            } else {
                items
                fullWidth { footer }
            }
        }
    }

    @ViewBuilder
    private var items: some View {
        ForEach(Array(state.items.enumerated()), id: \.element.movie.id) { index, item in
            NavigationLink(value: MovieRoute(movieId: item.movie.id)) {
                MovieCard(item: item) { send(MovieListIntentToggleFavorite(movieId: item.movie.id)) }
                    .matchedTransitionSource(id: item.movie.id, in: transition)
            }
            .buttonStyle(.plain)
            .transition(.opacity)
            .onAppear {
                if index >= state.items.count - Theme.pagingPrefetchDistance {
                    send(MovieListIntentLoadNextPage.shared)
                }
            }
        }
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
            InlineErrorCard(
                title: .pagingErrorTitle,
                message: failure.error.shortMessage,
                actionTitle: .actionRetry
            ) { send(MovieListIntentRetry.shared) }
        default:
            EmptyView()
        }
    }

    @ViewBuilder
    private func errorState(_ error: DataError) -> some View {
        if health == .offline {
            StateView(
                systemImage: "wifi.slash",
                title: .offlineEmptyTitle,
                message: .offlineEmptyMessage,
                primary: .init(title: .actionTryAgain) { send(MovieListIntentRetry.shared) },
                secondary: .init(title: .actionOpenFavorites, perform: onOpenFavorites)
            )
        } else {
            StateView(
                systemImage: "exclamationmark.triangle",
                title: .moviesErrorTitle,
                message: error.message,
                primary: .init(title: .actionTryAgain) { send(MovieListIntentRetry.shared) }
            )
        }
    }

    private var emptyState: some View {
        StateView(
            systemImage: "film.stack",
            title: state.category.emptyTitle,
            message: .moviesEmptyMessage,
            primary: state.category == .nowPlaying ? nil : .init(title: .actionShowNowPlaying) {
                send(MovieListIntentSelectCategory(category: .nowPlaying))
            }
        )
    }

    /// Spans every grid column.
    private func fullWidth(@ViewBuilder _ content: () -> some View) -> some View {
        content()
            .frame(maxWidth: .infinity)
            .gridCellColumns(columns.count)
    }

    /// Spans every column and fills most of the screen, centring a full-screen state below the picker.
    private func fullScreen(@ViewBuilder _ content: () -> some View) -> some View {
        content()
            .frame(maxWidth: .infinity)
            .containerRelativeFrame(.vertical, alignment: .center) { length, _ in length * 0.7 }
            .gridCellColumns(columns.count)
    }
}

/// The pinned category filter.
private struct CategoryPicker: View {
    let selection: MovieCategory
    let onSelect: @MainActor (MovieCategory) -> Void

    var body: some View {
        Picker(selection: Binding(get: { selection }, set: { onSelect($0) })) {
            ForEach(MovieCategory.displayOrder, id: \.self) { category in
                Text(category.title).tag(category)
            }
        } label: {
            Text(.moviesCategoryPicker)
        }
        .pickerStyle(.segmented)
        .padding(.vertical, Theme.Spacing.s)
        .background(Theme.Palette.background)
    }
}
