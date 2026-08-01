import SwiftUI

/// The recurring "Favorites" / "All lines" section header shared by the
/// Schedules board and the Search results list.
struct ListSectionHeader: View {
    let title: LocalizedStringKey

    var body: some View {
        Text(title)
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}
