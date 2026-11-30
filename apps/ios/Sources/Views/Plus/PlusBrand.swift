import SwiftUI

/// "Busu+" set as one word: the plus is a letter like the others, in the same
/// colour and weight.
struct PlusLockup: View {
    var size: CGFloat = 18

    var body: some View {
        Text(verbatim: "Busu+")
            .font(.system(size: size, weight: .black))
    }
}

/// A small purple chip, gold for Lifetime: the plan cards' badges, the app
/// icons' marks and the gift's chip (`PlusGiftChip`).
struct PlusBadge: View {
    let text: Text
    var isGold = false
    /// An SF Symbol before the text: the lock on an icon that isn't yours yet.
    var symbol: String?
    /// The text size at the default Dynamic Type size; the padding grows with it.
    var size: CGFloat = 13
    @ScaledMetric(relativeTo: .caption) private var scale: CGFloat = 1

    var body: some View {
        let grow = size / 13
        HStack(spacing: DS.Space.xs) {
            if let symbol {
                Image(systemName: symbol)
                    .accessibilityHidden(true)
            }
            text
        }
        .font(.system(size: size * scale, weight: .heavy))
        .foregroundStyle(isGold ? PlusPalette.goldInk : PlusPalette.accent)
        .padding(.vertical, DS.Space.xs * grow)
        .padding(.horizontal, 10 * grow)
        .background(isGold ? PlusPalette.goldChip : PlusPalette.chip, in: .rect(cornerRadius: DS.Radii.pill))
    }
}

/// The bus, drawn two ways: whole from the side over the paywall's maker
/// line, and a band of its windows over a subscription's thank-you.
enum PlusBusArt: String {
    case side = "PlusMakerBusSide"
    case windows = "PlusMakerBusWindows"

    var image: Image {
        Image(decorative: rawValue)
    }
}
