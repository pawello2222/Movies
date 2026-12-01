import SwiftUI

/// A placeholder cell shown while the first page loads.
struct MovieCardSkeleton: View {
    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.s) {
            RoundedRectangle(cornerRadius: Theme.Radius.poster, style: .continuous)
                .fill(Theme.Palette.skeleton)
                .aspectRatio(Theme.Size.posterAspectRatio, contentMode: .fit)
            Capsule()
                .fill(Theme.Palette.skeleton)
                .frame(height: Theme.Size.skeletonTitleHeight)
                .padding(.trailing, Theme.Spacing.xxl)
            Capsule()
                .fill(Theme.Palette.skeleton)
                .frame(width: Theme.Size.skeletonMetaWidth, height: Theme.Size.skeletonMetaHeight)
        }
        .shimmer()
        .accessibilityHidden(true)
    }
}
