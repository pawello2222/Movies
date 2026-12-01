import SwiftUI

@main
struct MoviesApp: App {
    @State private var container = DIContainer.live()

    var body: some Scene {
        WindowGroup {
            AppRootView(container: container)
        }
    }
}
