import SwiftUI

/// A full-screen empty / error / offline state built on `ContentUnavailableView`.
struct AppStateView: View {
    struct Action {
        let title: LocalizedStringResource
        let perform: () -> Void
    }

    let systemImage: String
    let title: LocalizedStringResource
    let message: LocalizedStringResource
    var primary: Action?
    var secondary: Action?

    var body: some View {
        ContentUnavailableView {
            Label {
                Text(title)
            } icon: {
                Image(systemName: systemImage)
            }
        } description: {
            Text(message)
        } actions: {
            actions
        }
    }

    @ViewBuilder
    private var actions: some View {
        if let primary {
            Button(action: primary.perform) {
                Text(primary.title).frame(minWidth: Theme.Size.stateButtonMinWidth)
            }
            .buttonStyle(.borderedProminent)
            .buttonBorderShape(.capsule)
            .controlSize(.large)
            .foregroundStyle(Theme.Palette.onAccent)
        }
        if let secondary {
            Button(action: secondary.perform) {
                Text(secondary.title)
            }
            .buttonStyle(.borderless)
        }
    }
}
