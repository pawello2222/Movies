import SwiftUI

/// The skeleton shimmer: a highlight sweeping left to right. Static under Reduce Motion.
private struct Shimmer: ViewModifier {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var phase: CGFloat = -1

    func body(content: Content) -> some View {
        content
            .overlay {
                if !reduceMotion {
                    highlight(masking: content)
                }
            }
            .onAppear(perform: startAnimating)
    }

    private func highlight(masking content: Content) -> some View {
        GeometryReader { proxy in
            LinearGradient(
                colors: [
                    .clear, Theme.Palette.skeletonHighlight.opacity(Theme.Motion.shimmerHighlightOpacity), .clear,
                ],
                startPoint: .leading,
                endPoint: .trailing
            )
            .frame(width: proxy.size.width * Theme.Motion.shimmerBandWidth)
            .offset(x: phase * proxy.size.width * Theme.Motion.shimmerTravel)
        }
        .mask(content)
        .allowsHitTesting(false)
    }

    private func startAnimating() {
        guard !reduceMotion else { return }
        withAnimation(.linear(duration: Theme.Motion.shimmerDuration).repeatForever(autoreverses: false)) {
            phase = 1
        }
    }
}

extension View {
    func shimmer() -> some View {
        modifier(Shimmer())
    }
}
