import SwiftUI

extension View {
    /// Floating-chrome background: Liquid Glass on iOS 26+, a regular material before.
    @ViewBuilder
    func glassBackground(in shape: some Shape = Capsule(), interactive: Bool = false) -> some View {
        if #available(iOS 26.0, *) {
            glassEffect(interactive ? .regular.interactive() : .regular, in: shape)
        } else {
            background(.regularMaterial, in: shape)
        }
    }
}
