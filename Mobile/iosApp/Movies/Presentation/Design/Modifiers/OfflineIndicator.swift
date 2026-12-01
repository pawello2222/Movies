import Shared
import SwiftUI

extension EnvironmentValues {
    /// Whether the device has no connection, as shown by the offline capsule. Failed posters retry when it clears.
    @Entry var isOffline = false
}

extension View {
    /// Pins the offline capsule above the tab bar without covering content, and tells the content (`isOffline`)
    /// whether the device is offline.
    func offlineIndicator(health: AppHealth) -> some View {
        modifier(OfflineIndicator(isOffline: health == .offline))
    }
}

private struct OfflineIndicator: ViewModifier {
    let isOffline: Bool

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content
            .environment(\.isOffline, isOffline)
            .safeAreaInset(edge: .bottom, spacing: 0) {
                if isOffline {
                    OfflineCapsule()
                        .padding(.bottom, Theme.Spacing.s)
                        .transition(reduceMotion ? .opacity : .move(edge: .bottom).combined(with: .opacity))
                }
            }
            .animation(Theme.Motion.status, value: isOffline)
    }
}
