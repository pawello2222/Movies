import SwiftUI

/// A compact message with a retry, shown inline with content (next page, details, stale list).
struct AppInlineErrorCard: View {
    let title: LocalizedStringResource
    let message: LocalizedStringResource
    let actionTitle: LocalizedStringResource
    var systemImage = "exclamationmark.triangle.fill"
    let action: () -> Void

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    var body: some View {
        let layout =
            dynamicTypeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: Theme.Spacing.m))
            : AnyLayout(HStackLayout(alignment: .center, spacing: Theme.Spacing.m))
        layout {
            Image(systemName: systemImage)
                .font(.title3)
                .foregroundStyle(Theme.Palette.accent)
                .accessibilityHidden(true)
            texts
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

    private var texts: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.xxs) {
            Text(title).font(.subheadline.weight(.semibold))
            Text(message).font(.footnote).foregroundStyle(Theme.Palette.textSecondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
