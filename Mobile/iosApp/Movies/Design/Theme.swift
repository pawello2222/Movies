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

    nonisolated enum Size {
        static let posterAspectRatio: CGFloat = 2.0 / 3.0
        static let heroPosterWidth: CGFloat = 216
        static let thumbnailWidth: CGFloat = 60
        static let minimumHitTarget: CGFloat = 44
        static let cardHeartDiameter: CGFloat = 32
        static let primaryButtonHeight: CGFloat = 50
        static let stateButtonMinWidth: CGFloat = 160
        static let popoverWidth: CGFloat = 300
        static let popoverMaxHeight: CGFloat = 420
        static let skeletonTitleHeight: CGFloat = 12
        static let skeletonMetaHeight: CGFloat = 10
        static let skeletonMetaWidth: CGFloat = 64
        static let skeletonLineHeight: CGFloat = 12
        /// Poster widths are rounded up to this step before downsampling, so tiny layout changes reuse the cache.
        static let posterWidthStep: CGFloat = 50
    }

    enum Palette {
        static let accent = Color.accentColor
        static let onAccent = Color(.onAccent)
        static let textSecondary = Color(.textSecondary)
        static let favorite = Color(.favorite)
        static let destructive = Color(.destructive)
        static let surface = Color(.secondarySystemBackground)
        static let skeleton = Color(.skeleton)
        static let skeletonHighlight = Color(.skeletonHighlight)
        static let placeholderIcon = Color(.textSecondary).opacity(0.6)
    }

    enum Shadow {
        static let heroColor = Color.black.opacity(0.25)
        static let heroRadius: CGFloat = 24
        static let heroOffsetY: CGFloat = 12
    }

    enum Backdrop {
        static let blurRadius: CGFloat = 50
        static let opacity: Double = 0.45
    }

    enum Motion {
        static let favorite: Animation = .snappy(duration: 0.25)
        static let categorySwitch: Animation = .smooth(duration: 0.3)
        static let itemsAppear: Animation = .easeOut(duration: 0.2)
        static let appear: Animation = .easeOut(duration: 0.25)
        static let status: Animation = .smooth(duration: 0.35)
        static let shimmerDuration: Double = 1.2
        static let shimmerHighlightOpacity: Double = 0.9
        static let shimmerBandWidth: CGFloat = 0.6
        static let shimmerTravel: CGFloat = 1.6
        static let detailsContentOffset: CGFloat = 12
    }

    /// How close to the end of the list (in items) the next page is requested.
    static let pagingPrefetchDistance = 6
    /// Share of the visible height a full-screen state occupies below the category bar.
    static let fullScreenStateHeightRatio: CGFloat = 0.75
}
