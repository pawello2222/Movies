import SwiftUI

extension EnvironmentValues {
    /// Injected at the root (`RootView`); without one, posters show their placeholder.
    @Entry var posterPipeline: PosterPipeline?

    /// Local art for previews and snapshot tests (e.g. `preview://poster/1`); bypasses the pipeline.
    @Entry var posterOverride: PosterOverride?
}

/// Supplies poster art synchronously, so previews and snapshots render deterministically.
final class PosterOverride: Sendable {
    let image: @MainActor @Sendable (String) -> UIImage?

    init(image: @escaping @MainActor @Sendable (String) -> UIImage?) {
        self.image = image
    }
}

/// A 2:3 poster loaded through the `PosterPipeline`, decoded for the width it's actually shown at.
struct PosterImage: View {
    let url: String?
    var cornerRadius: CGFloat = Theme.Radius.poster

    @Environment(\.posterPipeline) private var pipeline
    @Environment(\.posterOverride) private var posterOverride
    @Environment(\.displayScale) private var displayScale
    @State private var width: CGFloat = 0
    @State private var image: UIImage?
    @State private var loadedKey: LoadKey?
    @State private var didFail = false

    private struct LoadKey: Equatable {
        let url: String?
        let width: CGFloat
    }

    var body: some View {
        Rectangle()
            .fill(Theme.Palette.surface)
            .aspectRatio(Theme.Size.posterAspectRatio, contentMode: .fit)
            .overlay { content }
            .clipShape(.rect(cornerRadius: cornerRadius, style: .continuous))
            .onGeometryChange(for: CGFloat.self) { proxy in
                (proxy.size.width / Theme.Size.posterWidthStep).rounded(.up) * Theme.Size.posterWidthStep
            } action: {
                width = $0
            }
            .task(id: LoadKey(url: url, width: width)) { await load(LoadKey(url: url, width: width)) }
            .accessibilityHidden(true)
    }

    @ViewBuilder
    private var content: some View {
        if let url, let override = posterOverride?.image(url) {
            Image(uiImage: override)
                .resizable()
                .scaledToFill()
        } else if let image {
            Image(uiImage: image)
                .resizable()
                .scaledToFill()
                .transition(.opacity)
        } else {
            Image(systemName: didFail || url == nil ? "film" : "photo")
                .font(.title2)
                .foregroundStyle(Theme.Palette.placeholderIcon)
        }
    }

    private func load(_ key: LoadKey) async {
        guard key.width > 0, key != loadedKey else { return }
        if key.url != loadedKey?.url {
            // A different poster: drop the old one. A size change keeps it visible until the sharper one arrives.
            image = nil
            didFail = false
        }
        guard let pipeline, let url = key.url.flatMap(URL.init(string:)) else { return }
        let maxPixelSize = Int(key.width / Theme.Size.posterAspectRatio * displayScale)
        do {
            let loaded = try await pipeline.image(for: url, maxPixelSize: maxPixelSize)
            guard !Task.isCancelled else { return }
            loadedKey = key
            withAnimation(image == nil ? Theme.Motion.appear : nil) { image = loaded }
        } catch {
            // A cancelled load (the cell scrolled away or the URL changed) is not a failure.
            guard !Task.isCancelled else { return }
            didFail = true
            Log.posters.error("Poster failed to load: \(error.localizedDescription, privacy: .public)")
        }
    }
}
