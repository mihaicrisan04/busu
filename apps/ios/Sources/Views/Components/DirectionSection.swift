import SwiftUI

/// Titled origin → destination strip for the viewed direction, built from the
/// app's existing vocabulary: station pills stacked in travel order, the
/// nav-bar's "toward" arrow marking the destination, and the swap control.
struct DirectionSection: View {
    let origin: String
    let destination: String
    let color: Color
    var onSwap: (() -> Void)?

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.s) {
            Text("Direction")
                .dsSectionTitle()
            HStack(spacing: DS.Space.m) {
                VStack(alignment: .leading, spacing: DS.Space.s) {
                    StationPill(name: origin)
                    HStack(spacing: DS.Space.s) {
                        Image(systemName: "arrow.right.circle.fill")
                            .font(.footnote)
                            .foregroundStyle(color)
                        StationPill(name: destination)
                    }
                }
                Spacer(minLength: DS.Space.s)
                if let onSwap {
                    SwapDirectionButton(color: color, action: onSwap)
                }
            }
        }
    }
}
