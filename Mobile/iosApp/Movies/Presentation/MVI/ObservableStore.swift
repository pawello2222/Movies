import Observation
import Shared

/// Bridges a shared Kotlin MVI store into SwiftUI: mirrors its state for observation and forwards intents. Each
/// feature uses it as its ViewModel through a typealias (e.g. `MovieListViewModel`).
///
/// The store does no work until `observe()` starts it. Views call `observe()` from `.task`, so collection follows the
/// view's lifetime; the store is closed when the ViewModel is released. Screens create their ViewModel once through
/// `LazyViewModel`.
@MainActor
@Observable
final class ObservableStore<Store: AnyObject, State: AnyObject, Intent: AnyObject> {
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

    /// Sends `intent` and returns once the store's state satisfies `isDone` (or the calling task is cancelled), e.g.
    /// so pull to refresh shows its spinner for the real duration. The store must have applied the intent's first
    /// state change before `dispatch` returns, so the first state read here already reflects it.
    func send(_ intent: Intent, until isDone: (State) -> Bool) async {
        send(intent)
        for await state in stateFlow where isDone(state) {
            return
        }
    }

    isolated deinit {
        closeStore()
    }
}
