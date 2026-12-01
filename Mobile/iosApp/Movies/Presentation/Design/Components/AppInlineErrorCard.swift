import SwiftUI

/// A compact message shown inline with content (next page, details, stale list), usually with a retry. The button
/// sits beside the text, and moves below it when the text would get cramped (large text, narrow screens).
struct AppInlineErrorCard: View {
    struct Action {
        let title: LocalizedStringResource
        let perform: () -> Void
    }

    let title: LocalizedStringResource
    let message: LocalizedStringResource
    var systemImage = "exclamationmark.triangle.fill"
    var action: Action?

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: Theme.Spacing.m) {
                icon
                // An ideal width of the minimum makes `ViewThatFits` keep this layout until the text would get narrower.
                texts.frame(
                    minWidth: Theme.Size.inlineCardTextMinWidth,
                    idealWidth: Theme.Size.inlineCardTextMinWidth,
                    maxWidth: .infinity
                )
                button
            }
            VStack(alignment: .leading, spacing: Theme.Spacing.m) {
                HStack(alignment: .firstTextBaseline, spacing: Theme.Spacing.m) {
                    icon
                    texts
                }
                button
            }
        }
        .padding(Theme.Spacing.l)
        .background(Theme.Palette.surface, in: .rect(cornerRadius: Theme.Radius.card, style: .continuous))
        .accessibilityElement(children: .combine)
    }

    private var icon: some View {
        Image(systemName: systemImage)
            .font(.title3)
            .foregroundStyle(Theme.Palette.accent)
            .accessibilityHidden(true)
    }

    private var texts: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.xxs) {
            Text(title).font(.subheadline.weight(.semibold))
            Text(message).font(.footnote).foregroundStyle(Theme.Palette.textSecondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    private var button: some View {
        if let action {
            Button(action: action.perform) {
                Text(action.title)
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.capsule)
            .controlSize(.small)
        }
    }
}
