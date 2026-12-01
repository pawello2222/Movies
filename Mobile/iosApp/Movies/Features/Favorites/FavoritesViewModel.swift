import Shared

/// The Favorites tab's ViewModel: the shared `FavoritesStore` bridged into SwiftUI.
typealias FavoritesViewModel = ObservableStore<FavoritesStore, FavoritesState, FavoritesIntent>

extension ObservableStore where Store == FavoritesStore, State == FavoritesState, Intent == FavoritesIntent {
    convenience init(_ store: FavoritesStore) {
        self.init(
            store: store,
            state: store.state,
            start: { store.start() },
            dispatch: { store.dispatch(intent: $0) },
            close: { store.close() }
        )
    }
}
