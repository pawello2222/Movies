import SwiftUI

/// The small "Limited" toolbar chip shown while the backend is down and TMDB is used directly.
/// It explains itself in a popover with a "Check Again" action.
struct LimitedModeChip: View {
    let onCheckAgain: () -> Void

    @State private var isExplaining = false

    var body: some View {
        Button {
            isExplaining = true
        } label: {
            chipLabel
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(.statusLimitedAccessibility))
        .accessibilityHint(Text(.statusLimitedAccessibilityHint))
        .popover(isPresented: $isExplaining) {
            explanation
                .presentationCompactAdaptation(.popover)
        }
    }

    @ViewBuilder
    private var chipLabel: some View {
        let label = Label {
            Text(.statusLimited)
        } icon: {
            Image(systemName: "bolt.horizontal.circle")
        }
        .font(.footnote.weight(.semibold))
        .labelStyle(AppCompactLabelStyle())
        if #available(iOS 26.0, *) {
            // The navigation bar supplies the glass container.
            label
        } else {
            label
                .padding(.horizontal, Theme.Spacing.m)
                .padding(.vertical, Theme.Spacing.xs)
                .glassBackground()
        }
    }

    private var explanation: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: Theme.Spacing.m) {
                Text(.statusLimitedTitle).font(.headline)
                Text(.statusLimitedMessage)
                    .font(.subheadline)
                    .foregroundStyle(Theme.Palette.textSecondary)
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
        }
        .scrollBounceBehavior(.basedOnSize)
        .frame(idealWidth: Theme.Size.popoverWidth, maxHeight: Theme.Size.popoverMaxHeight)
    }
}
