import SwiftUI

/// The non-blocking offline capsule shown above the tab bar.
struct OfflineCapsule: View {
    var body: some View {
        HStack(spacing: Theme.Spacing.s) {
            Image(systemName: "wifi.slash")
                .font(.footnote.weight(.semibold))
            Text(.statusOfflineTitle).font(.footnote.weight(.semibold))
                + Text(verbatim: " · ").font(.footnote)
                + Text(.statusOfflineMessage).font(.footnote)
        }
        .foregroundStyle(.primary)
        .padding(.horizontal, Theme.Spacing.l)
        .padding(.vertical, Theme.Spacing.s)
        .glassBackground()
        .accessibilityElement(children: .combine)
    }
}

/// The small "Limited" toolbar chip shown while TMDB is used directly; explains itself in a popover.
struct LimitedModeChip: View {
    let onCheckAgain: () -> Void
    @State private var isExplaining = false

    var body: some View {
        Button {
            isExplaining = true
        } label: {
            Label {
                Text(.statusLimited)
            } icon: {
                Image(systemName: "bolt.horizontal.circle")
            }
            .font(.footnote.weight(.semibold))
            .labelStyle(CompactLabelStyle())
        }
        // Lives in the navigation bar, which supplies the glass container on iOS 26.
        .buttonStyle(.plain)
        .accessibilityLabel(Text(.statusLimitedAccessibility))
        .accessibilityHint(Text(.statusLimitedAccessibilityHint))
        .popover(isPresented: $isExplaining) {
            explanation
                .presentationCompactAdaptation(.popover)
        }
    }

    private var explanation: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.m) {
            Text(.statusLimitedTitle).font(.headline)
            Text(.statusLimitedMessage)
                .font(.subheadline)
                .foregroundStyle(Theme.Palette.textSecondary)
                .fixedSize(horizontal: false, vertical: true)
            Button {
                isExplaining = false
                onCheckAgain()
            } label: {
                Text(.actionCheckAgain).frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .buttonBorderShape(.capsule)
            .foregroundStyle(Theme.Palette.onAccent)
        }
        .padding(Theme.Spacing.xl)
        .frame(width: 300)
    }
}
