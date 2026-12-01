import SwiftUI

extension View {
    /// The list → details zoom (TOKENS: Motion). Under Reduce Motion the system's default transition is used,
    /// which honours the cross-fade preference.
    func movieZoomTransition(sourceID: Int32, in namespace: Namespace.ID) -> some View {
        modifier(MovieZoomTransition(sourceID: sourceID, namespace: namespace))
    }
}

private struct MovieZoomTransition: ViewModifier {
    let sourceID: Int32
    let namespace: Namespace.ID

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        if reduceMotion {
            content
        } else {
            content.navigationTransition(.zoom(sourceID: sourceID, in: namespace))
        }
    }
}
