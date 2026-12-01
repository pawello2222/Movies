import SwiftUI

/// The heart toggle. `.glass` floats over artwork (cards); `.plain` sits in toolbars and rows.
struct FavoriteButton: View {
    enum Style {
        case glass
        case plain
    }

    let isFavorite: Bool
    var style: Style = .plain
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            icon
        }
        .buttonStyle(.plain)
        .frame(minWidth: Theme.Size.minimumHitTarget, minHeight: Theme.Size.minimumHitTarget)
        .contentShape(.rect)
        .sensoryFeedback(.impact(weight: .light), trigger: isFavorite)
        .accessibilityLabel(Text(isFavorite ? .favoriteRemove : .favoriteAdd))
        .accessibilityAddTraits(isFavorite ? .isSelected : [])
    }

    @ViewBuilder
    private var icon: some View {
        let image = Image(systemName: isFavorite ? "heart.fill" : "heart")
            .foregroundStyle(isFavorite ? Theme.Palette.favorite : style == .glass ? .primary : Theme.Palette.accent)
            .contentTransition(.symbolEffect(.replace))
            .symbolEffect(.bounce, value: isFavorite)
        switch style {
        case .glass:
            image
                .font(.system(size: 15, weight: .semibold))
                .frame(width: Theme.Size.cardHeartDiameter, height: Theme.Size.cardHeartDiameter)
                .glassBackground(in: Circle())
        case .plain:
            image.font(.body.weight(.semibold))
        }
    }
}
