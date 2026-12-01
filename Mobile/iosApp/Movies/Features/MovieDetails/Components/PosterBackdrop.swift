import SwiftUI

/// A heavily blurred, faded copy of the poster behind the details content. Decoded small: the blur hides the detail.
struct PosterBackdrop: View {
    let url: String?

    var body: some View {
        GeometryReader { proxy in
            PosterImageView(url: url, cornerRadius: 0, decodeWidth: Theme.Size.backdropDecodeWidth)
                .frame(width: proxy.size.width)
                .blur(radius: Theme.Backdrop.blurRadius)
                .opacity(Theme.Backdrop.opacity)
                .mask(LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .center))
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }
}
