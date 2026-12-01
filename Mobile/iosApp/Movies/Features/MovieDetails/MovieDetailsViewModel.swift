import Shared

/// The details screen's ViewModel: the shared `MovieDetailsStore` bridged into SwiftUI.
typealias MovieDetailsViewModel = ObservableStore<MovieDetailsStore, MovieDetailsState, MovieDetailsIntent>

extension ObservableStore where Store == MovieDetailsStore, State == MovieDetailsState, Intent == MovieDetailsIntent {
    convenience init(_ store: MovieDetailsStore) {
        self.init(
            store: store,
            state: store.state,
            start: { store.start() },
            dispatch: { store.dispatch(intent: $0) },
            close: { store.close() }
        )
    }
}
