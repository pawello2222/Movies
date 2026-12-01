import Shared

/// The app-wide status ViewModel behind the offline capsule and the Limited chip.
typealias AppStatusViewModel = ObservableStore<AppStatusStore, AppStatusState, AppStatusIntent>

extension ObservableStore where Store == AppStatusStore, State == AppStatusState, Intent == AppStatusIntent {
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
