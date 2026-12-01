import SwiftUI

/// The non-blocking offline capsule shown above the tab bar.
struct OfflineCapsule: View {
    var body: some View {
        Label {
            Text(.statusOfflineSummary)
        } icon: {
            Image(systemName: "wifi.slash")
        }
        .font(.footnote.weight(.semibold))
        .foregroundStyle(.primary)
        .padding(.horizontal, Theme.Spacing.l)
        .padding(.vertical, Theme.Spacing.s)
        .glassBackground()
        .accessibilityElement(children: .combine)
    }
}
