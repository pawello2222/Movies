import Network

/// Reports internet reachability from `NWPathMonitor` on the main actor.
@MainActor
final class NetworkMonitor {
    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(label: "com.tersacore.movies.network-monitor")

    func start(onChange: @escaping @MainActor (Bool) -> Void) {
        monitor.pathUpdateHandler = { path in
            let isOnline = path.status == .satisfied
            Task { @MainActor in onChange(isOnline) }
        }
        monitor.start(queue: queue)
    }

    deinit {
        monitor.cancel()
    }
}
