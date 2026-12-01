import Shared

/// The Movies tab's ViewModel: the shared `MovieListStore` bridged into SwiftUI.
typealias MovieListViewModel = ObservableStore<MovieListStore, MovieListState, MovieListIntent>

extension ObservableStore where Store == MovieListStore, State == MovieListState, Intent == MovieListIntent {
    convenience init(_ store: MovieListStore) {
        self.init(
            store: store,
            state: store.state,
            start: { store.start() },
            dispatch: { store.dispatch(intent: $0) },
            close: { store.close() }
        )
    }

    /// Reloads page 1 and returns once it finished, so pull-to-refresh shows its spinner for the real duration.
    /// The store marks the reload before `dispatch` returns, so the first state read here already reflects it.
    func refresh() async {
        send(MovieListIntentRefresh.shared)
        for await state in stateFlow where !state.isReloading {
            return
        }
    }
}
