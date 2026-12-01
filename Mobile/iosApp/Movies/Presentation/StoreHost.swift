import Observation
import Shared

/// Bridges a shared Kotlin MVI store into SwiftUI: mirrors its state for observation and forwards intents.
///
/// Views call `observe()` from `.task`, so collection follows the view's lifetime; the store is closed when the
/// host is released.
@MainActor
@Observable
final class StoreHost<State: AnyObject, Intent: AnyObject> {
    private(set) var state: State

    @ObservationIgnored private let stateFlow: SkieSwiftStateFlow<State>
    @ObservationIgnored private let dispatchIntent: (Intent) -> Void
    @ObservationIgnored private let closeStore: () -> Void

    init(
        state stateFlow: SkieSwiftStateFlow<State>,
        dispatch: @escaping (Intent) -> Void,
        close: @escaping () -> Void
    ) {
        self.stateFlow = stateFlow
        self.state = stateFlow.value
        self.dispatchIntent = dispatch
        self.closeStore = close
    }

    func observe() async {
        for await newState in stateFlow {
            state = newState
        }
    }

    /// Suspends until the store's state satisfies `predicate` (used to end pull-to-refresh).
    func waitUntil(_ predicate: (State) -> Bool) async {
        if predicate(state) { return }
        for await newState in stateFlow where predicate(newState) {
            return
        }
    }

    func send(_ intent: Intent) {
        dispatchIntent(intent)
    }

    isolated deinit {
        closeStore()
    }
}

typealias MovieListHost = StoreHost<MovieListState, MovieListIntent>
typealias MovieDetailsHost = StoreHost<MovieDetailsState, MovieDetailsIntent>
typealias FavoritesHost = StoreHost<FavoritesState, FavoritesIntent>
typealias AppStatusHost = StoreHost<AppStatusState, AppStatusIntent>

extension StoreHost where State == MovieListState, Intent == MovieListIntent {
    convenience init(_ store: MovieListStore) {
        self.init(state: store.state, dispatch: { store.dispatch(intent: $0) }, close: { store.close() })
    }
}

extension StoreHost where State == MovieDetailsState, Intent == MovieDetailsIntent {
    convenience init(_ store: MovieDetailsStore) {
        self.init(state: store.state, dispatch: { store.dispatch(intent: $0) }, close: { store.close() })
    }
}

extension StoreHost where State == FavoritesState, Intent == FavoritesIntent {
    convenience init(_ store: FavoritesStore) {
        self.init(state: store.state, dispatch: { store.dispatch(intent: $0) }, close: { store.close() })
    }
}

extension StoreHost where State == AppStatusState, Intent == AppStatusIntent {
    convenience init(_ store: AppStatusStore) {
        self.init(state: store.state, dispatch: { store.dispatch(intent: $0) }, close: { store.close() })
    }
}
