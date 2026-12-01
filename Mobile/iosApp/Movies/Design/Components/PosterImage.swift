import SwiftUI

extension EnvironmentValues {
    /// Injected at the root by `AppEnvironment`; without one, posters show their placeholder.
    @Entry var posterPipeline: PosterPipeline?
}

/// A 2:3 poster loaded through the `PosterPipeline`, with a placeholder and a fade-in.
struct PosterImage: View {
    let url: String?
    /// The largest width (in points) this poster is shown at; drives downsampling.
    let targetWidth: CGFloat
    var cornerRadius: CGFloat = Theme.Radius.poster

    @Environment(\.posterPipeline) private var pipeline
    @Environment(\.displayScale) private var displayScale
    @State private var image: UIImage?
    @State private var didFail = false

    var body: some View {
        Rectangle()
            .fill(Theme.Palette.surface)
            .aspectRatio(Theme.Size.posterAspectRatio, contentMode: .fit)
            .overlay { content }
            .clipShape(.rect(cornerRadius: cornerRadius, style: .continuous))
            .task(id: url) { await load() }
            .accessibilityHidden(true)
    }

    @ViewBuilder
    private var content: some View {
        if let image {
            Image(uiImage: image)
                .resizable()
                .scaledToFill()
                .transition(.opacity)
        } else {
            Image(systemName: didFail || url == nil ? "film" : "photo")
                .font(.title2)
                .foregroundStyle(Theme.Palette.textSecondary.opacity(0.6))
        }
    }

    private func load() async {
        image = nil
        didFail = false
        guard let pipeline, let url = url.flatMap(URL.init(string:)) else { return }
        let maxPixelSize = Int(targetWidth / Theme.Size.posterAspectRatio * displayScale)
        do {
            let loaded = try await pipeline.image(for: url, maxPixelSize: maxPixelSize)
            withAnimation(Theme.Motion.appear) { image = loaded }
        } catch {
            // A cancelled load (the cell scrolled away or the URL changed) is not a failure.
            if !Task.isCancelled { didFail = true }
        }
    }
}
