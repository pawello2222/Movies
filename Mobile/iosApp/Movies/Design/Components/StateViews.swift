import SwiftUI

/// A full-screen empty / error / offline state built on `ContentUnavailableView`.
struct StateView: View {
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
            if let primary {
                Button(action: primary.perform) {
                    Text(primary.title).frame(minWidth: 160)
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
}

/// A compact error with a retry, used inline below content (next page, details).
struct InlineErrorCard: View {
    let title: LocalizedStringResource
    let message: LocalizedStringResource
    let actionTitle: LocalizedStringResource
    let action: () -> Void

    var body: some View {
        HStack(alignment: .center, spacing: Theme.Spacing.m) {
            Image(systemName: "exclamationmark.triangle.fill")
                .font(.title3)
                .foregroundStyle(Theme.Palette.accent)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: Theme.Spacing.xxs) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(message).font(.footnote).foregroundStyle(Theme.Palette.textSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: action) {
                Text(actionTitle)
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.capsule)
            .controlSize(.small)
        }
        .padding(Theme.Spacing.l)
        .background(Theme.Palette.surface, in: .rect(cornerRadius: Theme.Radius.card, style: .continuous))
        .accessibilityElement(children: .combine)
    }
}
