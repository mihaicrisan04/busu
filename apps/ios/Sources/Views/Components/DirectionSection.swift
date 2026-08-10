import SwiftUI

/// Titled origin → destination card for the viewed direction — a mini route
/// spine in the line colour (hollow ring at the origin, the same ring filled at
/// the terminus) with the swap control, so flipping direction has an obvious
/// home above the timetable.
struct DirectionSection: View {
    let origin: String
    let destination: String
    let color: Color
    var onSwap: (() -> Void)?

    private let markerColumn: CGFloat = 16
    private let markerSize: CGFloat = 10

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.s) {
            Text("Direction")
                .dsSectionTitle()
            HStack(spacing: DS.Space.m) {
                VStack(alignment: .leading, spacing: 0) {
                    stop(name: origin, isTerminus: false)
                    connector
                    stop(name: destination, isTerminus: true)
                }
                Spacer(minLength: DS.Space.s)
                if let onSwap {
                    SwapDirectionButton(color: color, action: onSwap)
                }
            }
            .padding(DS.Space.card)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
        }
    }

    private func stop(name: String, isTerminus: Bool) -> some View {
        HStack(spacing: DS.Space.m) {
            Circle()
                .strokeBorder(color, lineWidth: 2)
                .background(Circle().fill(isTerminus ? color : .clear))
                .frame(width: markerSize, height: markerSize)
                .frame(width: markerColumn)
            Text(name)
                .font(isTerminus ? .subheadline.weight(.bold) : .subheadline.weight(.medium))
                .foregroundStyle(isTerminus ? .primary : .secondary)
                .lineLimit(1)
        }
    }

    /// Small rounded arrow joining the two markers, centred in their column —
    /// reads as "travels toward" at a glance.
    private var connector: some View {
        Image(systemName: "arrow.down")
            .font(.caption.weight(.bold))
            .foregroundStyle(color)
            .frame(width: markerColumn)
            .padding(.vertical, 3)
    }
}
