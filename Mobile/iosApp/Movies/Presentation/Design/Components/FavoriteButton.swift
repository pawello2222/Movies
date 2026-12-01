import SwiftUI

/// The heart toggle. `.glass` floats over artwork (cards); `.plain` sits in toolbars and rows.
/// Haptics and the bounce play only for the user's own taps, not for changes arriving from elsewhere.
struct FavoriteButton: View {
    enum Style {
        case glass
        case plain
    }

    let isFavorite: Bool
    var style: Style = .plain
    let action: () -> Void

    @State private var taps = 0
    @ScaledMetric(relativeTo: .footnote) private var glassDiameter = Theme.Size.cardHeartDiameter

    var body: some View {
        Button {
            taps += 1
            action()
        } label: {
            icon
                .frame(minWidth: Theme.Size.minimumHitTarget, minHeight: Theme.Size.minimumHitTarget)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.impact(weight: .light), trigger: taps)
        .accessibilityLabel(Text(isFavorite ? .favoriteRemove : .favoriteAdd))
    }

    @ViewBuilder
    private var icon: some View {
        let image = Image(systemName: isFavorite ? "heart.fill" : "heart")
            .foregroundStyle(tint)
            .contentTransition(.symbolEffect(.replace))
            .symbolEffect(.bounce, value: taps)
            .animation(Theme.Motion.favorite, value: isFavorite)
        switch style {
        case .glass:
            image
                .font(.footnote.weight(.semibold))
                .frame(width: glassDiameter, height: glassDiameter)
                .glassBackground(in: Circle(), interactive: true)
                // Keeps the circle off the artwork's edges at every text size; the hit area grows with it.
                .padding(Theme.Spacing.s)
        case .plain:
            image.font(.body.weight(.semibold))
        }
    }

    private var tint: Color {
        if isFavorite { return Theme.Palette.favorite }
        return style == .glass ? .primary : Theme.Palette.accent
    }
}
