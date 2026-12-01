import Shared
import SwiftUI

/// The category filter at the top of the Movies list.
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
