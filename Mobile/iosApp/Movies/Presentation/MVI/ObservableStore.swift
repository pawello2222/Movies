import Observation
import Shared

/// Bridges a shared Kotlin MVI store into SwiftUI: mirrors its state for observation and forwards intents. Each
/// feature uses it as its ViewModel through a typealias (e.g. `MovieListViewModel`).
///
/// Creating a viewModel is cheap: the store does no work until `observe()` starts it, so a viewModel that SwiftUI creates
/// and discards during a re-render never touches the network or the database. Views call `observe()` from `.task`,
/// so collection follows the view's lifetime; the store is closed when the viewModel is released.
@MainActor
@Observable
final class ObservableStore<Store: AnyObject, State: AnyObject, Intent: AnyObject> {
    private(set) var state: State

    @ObservationIgnored let store: Store
    @ObservationIgnored let stateFlow: SkieSwiftStateFlow<State>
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
