import SwiftUI

extension View {
    /// The list → details zoom (TOKENS: Motion). Applied unconditionally so the view's identity never changes; under
    /// Reduce Motion the system itself replaces the zoom with a cross-fade.
    func movieZoomTransition(sourceID: Int32, in namespace: Namespace.ID) -> some View {
        navigationTransition(.zoom(sourceID: sourceID, in: namespace))
    }
}
