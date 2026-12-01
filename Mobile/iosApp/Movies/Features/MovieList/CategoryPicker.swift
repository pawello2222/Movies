import Shared
import SwiftUI

/// The category filter, kept outside the scrolling content so it survives category switches.
struct CategoryPicker: View {
    let selection: MovieCategory
    let onSelect: @MainActor (MovieCategory) -> Void

    var body: some View {
        Picker(selection: Binding(get: { selection }, set: { onSelect($0) })) {
            ForEach(MovieCategory.displayOrder, id: \.self) { category in
                Text(category.title).tag(category)
            }
        } label: {
            Text(.moviesCategoryPicker)
        }
        .pickerStyle(.segmented)
        .padding(.horizontal, Theme.Spacing.screenMargin)
        .padding(.vertical, Theme.Spacing.s)
    }
}

extension View {
    /// Pins `bar` under the navigation bar so both read as one piece of chrome: on iOS 26 it joins the system scroll
    /// edge effect (Liquid Glass); before, it gets the same bar material the navigation bar uses.
    @ViewBuilder
    func categoryBar(@ViewBuilder _ bar: () -> some View) -> some View {
        if #available(iOS 26.0, *) {
            safeAreaBar(edge: .top, spacing: 0, content: bar)
        } else {
            safeAreaInset(edge: .top, spacing: 0) {
                bar().background(.bar)
            }
        }
    }
}
