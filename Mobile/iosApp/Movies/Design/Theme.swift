import SwiftUI

/// Design tokens (see Documentation/Design/TOKENS.md). Views use these instead of literal values.
enum Theme {
    enum Spacing {
        static let xxs: CGFloat = 2
        static let xs: CGFloat = 4
        static let s: CGFloat = 8
        static let m: CGFloat = 12
        static let l: CGFloat = 16
        static let xl: CGFloat = 20
        static let xxl: CGFloat = 24
        static let xxxl: CGFloat = 32
        static let huge: CGFloat = 40

        static let screenMargin: CGFloat = l
        static let gridColumnGap: CGFloat = m
        static let gridRowGap: CGFloat = xl
    }

    enum Radius {
        static let poster: CGFloat = 12
        static let heroPoster: CGFloat = 16
        static let thumbnail: CGFloat = 8
        static let card: CGFloat = 16
    }

    enum Size {
        static let posterAspectRatio: CGFloat = 2.0 / 3.0
        static let heroPosterWidth: CGFloat = 216
        static let thumbnailWidth: CGFloat = 60
        static let gridPosterWidth: CGFloat = 200
        static let minimumHitTarget: CGFloat = 44
        static let cardHeartDiameter: CGFloat = 32
        static let primaryButtonHeight: CGFloat = 50
        static let secondaryButtonHeight: CGFloat = 44
    }

    enum Palette {
        static let accent = Color.accentColor
        static let onAccent = Color(.onAccent)
        static let textSecondary = Color(.textSecondary)
        static let favorite = Color(.favorite)
        static let destructive = Color(.destructive)
        static let surface = Color(.secondarySystemBackground)
        static let background = Color(.systemBackground)
        static let skeletonHighlight = Color(.skeletonHighlight)
    }

    enum Motion {
        static let favorite: Animation = .snappy(duration: 0.25)
        static let categorySwitch: Animation = .smooth(duration: 0.3)
        static let appear: Animation = .easeOut(duration: 0.25)
        static let status: Animation = .smooth(duration: 0.35)
        static let shimmerDuration: Double = 1.2
        static let detailsContentOffset: CGFloat = 12
    }

    /// Movies to the end of the list when the next page is requested.
    static let pagingPrefetchDistance = 6
}
