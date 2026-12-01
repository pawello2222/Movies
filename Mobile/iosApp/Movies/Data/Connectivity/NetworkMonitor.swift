import Network

/// Reports internet reachability from `NWPathMonitor`, in order, on the main actor.
@MainActor
final class NetworkMonitor {
    private let monitor = NWPathMonitor()

    func start(onChange: @escaping @MainActor (Bool) -> Void) {
        monitor.pathUpdateHandler = { path in
            let isOnline = path.status == .satisfied
            // Updates are delivered on the main queue (see `start(queue:)`), so they keep their order.
            MainActor.assumeIsolated { onChange(isOnline) }
        }
        monitor.start(queue: .main)
    }

    deinit {
        monitor.cancel()
    }
}
