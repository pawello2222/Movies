import AVFoundation
import Shared
import SwiftUI

/// Plays a YouTube trailer in an embedded player, with a fallback to the YouTube app or website.
struct TrailerPlayerView: View {
    let trailer: Trailer

    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @State private var phase: YouTubePlayerView.Phase = .loading

    var body: some View {
        NavigationStack {
            player
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(.black)
                .navigationTitle(title)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { toolbar }
        }
        .preferredColorScheme(.dark)
        .onAppear(perform: activatePlaybackAudio)
    }

    private var title: Text {
        trailer.name.isEmpty ? Text(.trailerTitle) : Text(verbatim: trailer.name)
    }

    @ViewBuilder
    private var player: some View {
        ZStack {
            YouTubePlayerView(embedURL: trailer.embedUrl, phase: $phase) { openExternally($0) }
                .aspectRatio(16.0 / 9.0, contentMode: .fit)
                .opacity(phase == .failed ? 0 : 1)
            switch phase {
            case .loading:
                ProgressView().tint(.white).accessibilityLabel(Text(.trailerLoading))
            case .failed:
                AppStateView(
                    systemImage: "play.slash",
                    title: .trailerErrorTitle,
                    message: .trailerErrorMessage,
                    primary: .init(title: .trailerOpenYoutube) { openExternally(URL(string: trailer.watchUrl)) }
                )
            case .ready:
                EmptyView()
            }
        }
    }

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        ToolbarItem(placement: .confirmationAction) {
            Button {
                dismiss()
            } label: {
                Text(.actionDone)
            }
        }
        ToolbarItem(placement: .bottomBar) {
            Button {
                openExternally(URL(string: trailer.watchUrl))
            } label: {
                Label {
                    Text(.trailerOpenYoutube)
                } icon: {
                    Image(systemName: "arrow.up.right.square")
                }
            }
        }
    }

    private func openExternally(_ url: URL?) {
        guard let url else { return }
        openURL(url)
    }

    /// Lets trailer audio play even with the Ring/Silent switch set to silent, like any video app.
    private func activatePlaybackAudio() {
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        } catch {
            Log.trailer.error(
                "Setting the playback audio category failed: \(error.localizedDescription, privacy: .public)"
            )
        }
    }
}
