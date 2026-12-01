import SwiftUI

/// Icon and title with a tight gap, for inline metadata.
struct AppCompactLabelStyle: LabelStyle {
    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: Theme.Spacing.xxs) {
            configuration.icon.imageScale(.small)
            configuration.title
        }
    }
}
