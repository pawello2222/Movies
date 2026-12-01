import SwiftUI

extension View {
    /// Content fades gradually under the navigation bar (iOS 26+) instead of ending at a hard line.
    @ViewBuilder
    func softTopScrollEdge() -> some View {
        if #available(iOS 26.0, *) {
            scrollEdgeEffectStyle(.soft, for: .top)
        } else {
            self
        }
    }
}
