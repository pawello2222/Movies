import Shared
import SwiftUI
import WebKit

/// Plays a YouTube trailer in an embedded player, with a fallback to the YouTube app or website.
struct TrailerPlayerView: View {
    let trailer: Trailer

    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    var body: some View {
        NavigationStack {
            YouTubeEmbed(embedURL: trailer.embedUrl)
                .aspectRatio(16.0 / 9.0, contentMode: .fit)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(.black)
                .navigationTitle(Text(verbatim: trailer.name.isEmpty ? String(localized: .trailerTitle) : trailer.name))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button { dismiss() } label: { Text(.actionDone) }
                    }
                    ToolbarItem(placement: .bottomBar) {
                        if let url = URL(string: trailer.watchUrl) {
                            Button { openURL(url) } label: {
                                Label { Text(.trailerOpenYoutube) } icon: { Image(systemName: "arrow.up.right.square") }
                            }
                        }
                    }
                }
        }
        .preferredColorScheme(.dark)
    }
}

private struct YouTubeEmbed: UIViewRepresentable {
    let embedURL: String

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.allowsInlineMediaPlayback = true
        configuration.mediaTypesRequiringUserActionForPlayback = []
        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.isOpaque = false
        webView.backgroundColor = .black
        webView.scrollView.isScrollEnabled = false
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        guard context.coordinator.loadedURL != embedURL else { return }
        context.coordinator.loadedURL = embedURL
        // YouTube requires an identifiable origin for embeds; the app's bundle id serves as the referrer.
        let html = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;height:100%;background:#000}iframe{position:absolute;inset:0;width:100%;height:100%;border:0}</style>
        </head><body><iframe src="\(embedURL)" allow="autoplay; encrypted-media; picture-in-picture; fullscreen" allowfullscreen></iframe></body></html>
        """
        webView.loadHTMLString(html, baseURL: URL(string: "https://com.tersacore.movies"))
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator {
        var loadedURL: String?
    }
}
