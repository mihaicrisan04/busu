import SwiftUI

/// A small lead-in line that introduces the block beneath it — e.g.
/// "The next ⟨31⟩ leaves at:" or "Departs from ⟨origin⟩ in". Secondary by
/// default; emphasized runs (a `LineChip`, the origin name) set their own
/// colour/weight. Single line, scales down before truncating.
struct LeadInSubtitle<Content: View>: View {
    var spacing: CGFloat = 5
    @ViewBuilder var content: () -> Content

    init(spacing: CGFloat = 5, @ViewBuilder content: @escaping () -> Content) {
        self.spacing = spacing
        self.content = content
    }

    var body: some View {
        HStack(spacing: spacing) {
            content()
        }
        .font(.subheadline)
        .foregroundStyle(.secondary)
        .lineLimit(1)
        .minimumScaleFactor(0.85)
    }
}
