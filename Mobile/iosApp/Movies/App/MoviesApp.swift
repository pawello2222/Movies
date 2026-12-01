import AVFoundation
import SwiftUI

@main
struct MoviesApp: App {
    @State private var container = DIContainer.live()

    init() {
        Self.configureAudioSession()
    }

    var body: some Scene {
        WindowGroup {
            AppRootView(container: container)
        }
    }

    /// Trailers are the app's only audio: like any video app, they play even with the Ring/Silent switch on silent.
    /// Set once at launch, as Apple recommends; the category only takes effect while a trailer plays.
    private static func configureAudioSession() {
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        } catch {
            Log.app.error("Setting the playback audio category failed: \(error.localizedDescription, privacy: .public)")
        }
    }
}
