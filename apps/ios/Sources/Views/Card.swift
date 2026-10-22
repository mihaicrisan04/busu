import SwiftUI
import UIKit

/// Bevel-style nested container: a content panel inset inside a slightly darker
/// frame whose padding reads as a soft border. The frame is always a notch
/// *darker* than the interior in both light and dark, so it stays visible
/// without being heavy. Use `Card { … }` or `someView.card()`.
///
/// NOTE: the bevel treatment is **not finalised** — inset/radius/colours are
/// likely to be redesigned; don't treat these exact values as canonical.
struct Card<Content: View>: View {
    var padding: CGFloat = DS.Space.card
    var shadow: Bool = false
    @ViewBuilder var content: Content

    var body: some View {
        content
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(padding)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .padding(DS.Space.xs) // the darker frame shows through here as a soft border
            .background(Color.cardBorder, in: .rect(cornerRadius: DS.Radii.cardFrame))
            .shadow(color: shadow ? .black.opacity(0.06) : .clear,
                    radius: shadow ? 8 : 0, y: shadow ? 2 : 0)
    }
}

extension View {
    /// Wrap any view in a `Card`.
    func card(padding: CGFloat = DS.Space.card, shadow: Bool = false) -> some View {
        Card(padding: padding, shadow: shadow) { self }
    }
}

extension Color {
    /// Card content surface — Apple's grouped "card" colour, one elevation step
    /// above the page background (`systemGroupedBackground`) in both themes *and*
    /// inside sheets (where the system elevates backgrounds), so a card never
    /// blends into the sheet.
    static let cardInterior = Color(.secondarySystemGroupedBackground)

    /// Card frame/border — always a notch darker than `cardInterior`: a faint
    /// grey in light, near-black in dark.
    static let cardBorder = Color(UIColor { trait in
        trait.userInterfaceStyle == .dark
            ? UIColor(white: 0.045, alpha: 1)
            : UIColor(white: 0.93, alpha: 1)
    })
}
