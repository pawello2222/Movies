import SwiftUI
import WebKit

/// The YouTube embed. Only the embed itself loads inside the web view; any link the player opens
/// ("Watch on YouTube", channel pages) goes to the system instead of replacing the player.
struct YouTubePlayerView: UIViewRepresentable {
    enum Phase: Equatable {
        case loading
        case ready
        case failed
    }

    let embedURL: String
    @Binding var phase: Phase
    let openExternally: (URL) -> Void

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.allowsInlineMediaPlayback = true
        configuration.mediaTypesRequiringUserActionForPlayback = []
        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.isOpaque = false
        webView.backgroundColor = UIColor(Theme.Palette.playerBackground)
        webView.scrollView.isScrollEnabled = false
        webView.navigationDelegate = context.coordinator
        webView.uiDelegate = context.coordinator
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        context.coordinator.parent = self
        guard context.coordinator.loadedURL != embedURL else { return }
        context.coordinator.loadedURL = embedURL
        webView.loadHTMLString(Self.html(embedding: embedURL), baseURL: Self.origin)
    }

    func makeCoordinator() -> Coordinator { Coordinator(parent: self) }

    /// YouTube requires an identifiable origin for embeds; the app's bundle id serves as the referrer.
    private static let origin = URL(string: "https://com.tersacore.movies")

    private static func html(embedding url: String) -> String {
        let source =
            url
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "<", with: "&lt;")
        return """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>html,body{margin:0;height:100%;background:#000}\
            iframe{position:absolute;inset:0;width:100%;height:100%;border:0}</style></head>
            <body><iframe src="\(source)" allow="autoplay; encrypted-media; picture-in-picture; fullscreen" \
            allowfullscreen></iframe></body></html>
            """
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate {
        var parent: YouTubePlayerView
        var loadedURL: String?

        init(parent: YouTubePlayerView) {
            self.parent = parent
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction
        ) async -> WKNavigationActionPolicy {
            let isTopLevelLink =
                navigationAction.targetFrame?.isMainFrame == true
                && navigationAction.navigationType == .linkActivated
            guard isTopLevelLink, let url = navigationAction.request.url else { return .allow }
            parent.openExternally(url)
            return .cancel
        }

        /// `target="_blank"` links (e.g. "Watch on YouTube") would otherwise do nothing.
        func webView(
            _ webView: WKWebView,
            createWebViewWith configuration: WKWebViewConfiguration,
            for navigationAction: WKNavigationAction,
            windowFeatures: WKWindowFeatures
        ) -> WKWebView? {
            if let url = navigationAction.request.url { parent.openExternally(url) }
            return nil
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation?) {
            parent.phase = .ready
        }

        func webView(_ webView: WKWebView, didFail navigation: WKNavigation?, withError error: any Error) {
            fail(with: error)
        }

        func webView(
            _ webView: WKWebView,
            didFailProvisionalNavigation navigation: WKNavigation?,
            withError error: any Error
        ) {
            fail(with: error)
        }

        private func fail(with error: any Error) {
            Log.trailer.error("Trailer failed to load: \(error.localizedDescription, privacy: .public)")
            parent.phase = .failed
        }
    }
}
