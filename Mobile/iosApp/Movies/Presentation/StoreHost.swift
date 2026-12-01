import Observation
import Shared

/// Bridges a shared Kotlin MVI store into SwiftUI: mirrors its state for observation and forwards intents.
///
/// Creating a host is cheap: the store does no work until `observe()` starts it, so a host that SwiftUI creates
/// and discards during a re-render never touches the network or the database. Views call `observe()` from `.task`,
/// so collection follows the view's lifetime; the store is closed when the host is released.
@MainActor
@Observable
final class StoreHost<Store: AnyObject, State: AnyObject, Intent: AnyObject> {
    private(set) var state: State

    @ObservationIgnored let store: Store
    @ObservationIgnored private let stateFlow: SkieSwiftStateFlow<State>
    @ObservationIgnored private let startStore: () -> Void
    @ObservationIgnored private let dispatchIntent: (Intent) -> Void
    @ObservationIgnored private let closeStore: () -> Void

    init(
        store: Store,
        state stateFlow: SkieSwiftStateFlow<State>,
        start: @escaping () -> Void,
        dispatch: @escaping (Intent) -> Void,
        close: @escaping () -> Void
    ) {
        self.store = store
        self.stateFlow = stateFlow
        self.state = stateFlow.value
        self.startStore = start
        self.dispatchIntent = dispatch
        self.closeStore = close
    }

    /// Starts the store (idempotent) and mirrors its state until the calling task is cancelled.
    func observe() async {
        startStore()
        for await newState in stateFlow {
            state = newState
        }
    }

    func send(_ intent: Intent) {
        dispatchIntent(intent)
    }

    isolated deinit {
        closeStore()
    }
}

typealias MovieListHost = StoreHost<MovieListStore, MovieListState, MovieListIntent>
typealias MovieDetailsHost = StoreHost<MovieDetailsStore, MovieDetailsState, MovieDetailsIntent>
typealias FavoritesHost = StoreHost<FavoritesStore, FavoritesState, FavoritesIntent>
typealias AppStatusHost = StoreHost<AppStatusStore, AppStatusState, AppStatusIntent>

extension StoreHost where Store == MovieListStore, State == MovieListState, Intent == MovieListIntent {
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

extension StoreHost where Store == MovieDetailsStore, State == MovieDetailsState, Intent == MovieDetailsIntent {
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

extension StoreHost where Store == FavoritesStore, State == FavoritesState, Intent == FavoritesIntent {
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

extension StoreHost where Store == AppStatusStore, State == AppStatusState, Intent == AppStatusIntent {
    convenience init(_ store: AppStatusStore) {
        self.init(
            store: store,
            state: store.state,
            start: { store.start() },
            dispatch: { store.dispatch(intent: $0) },
            close: { store.close() }
        )
    }
}
