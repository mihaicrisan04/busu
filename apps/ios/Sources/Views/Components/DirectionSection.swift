import SwiftUI

/// Titled origin → destination card for the viewed direction — a mini route
/// spine in the line colour (hollow ring at the origin, the same ring filled at
/// the terminus) with the swap control. Built to be read at a glance: the
/// destination is the big heavy line, the origin the quieter one above it.
struct DirectionSection: View {
    let origin: String
    let destination: String
    let color: Color
    var onSwap: (() -> Void)?

    private let markerColumn: CGFloat = 20
    private let markerSize: CGFloat = 13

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
                .strokeBorder(color, lineWidth: isTerminus ? 3 : 2.5)
                .background(Circle().fill(isTerminus ? color : .clear))
                .frame(width: markerSize, height: markerSize)
                .frame(width: markerColumn)
            Text(name)
                .font(isTerminus ? .title3.weight(.heavy) : .headline.weight(.semibold))
                .foregroundStyle(isTerminus ? .primary : .secondary)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
        }
    }

    /// Small rounded arrow joining the two markers, centred in their column —
    /// reads as "travels toward" at a glance.
    private var connector: some View {
        Image(systemName: "arrow.down")
            .font(.subheadline.weight(.heavy))
            .foregroundStyle(color)
            .frame(width: markerColumn)
            .padding(.vertical, 4)
    }
}
