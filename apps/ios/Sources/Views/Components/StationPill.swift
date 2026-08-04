import SwiftUI

/// Inline neutral station-name pill for lead-in sentences — the station sibling
/// of `LineChip` (same shape and scale, surface fill instead of a line tint).
struct StationPill: View {
    let name: String

    var body: some View {
        Text(name)
            .font(.subheadline.weight(.semibold))
            .lineLimit(1)
            .padding(.horizontal, DS.Space.s)
            .padding(.vertical, 3)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.pill))
            .litCard(cornerRadius: DS.Radii.pill)
    }
}

/// Flat circular direction-swap control — sits beside a section title and flips
/// the sheet's direction like the nav-bar title menu. No haptic of its own: the
/// sheet already emits selection feedback on any direction change.
struct SwapDirectionButton: View {
    let color: Color
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: "arrow.up.arrow.down")
                .font(.subheadline.weight(.bold))
                .foregroundStyle(color)
                .frame(width: 34, height: 34)
                .background(color.opacity(0.14), in: .circle)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel("Swap direction")
    }
}
