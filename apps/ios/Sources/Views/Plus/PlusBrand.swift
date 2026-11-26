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

/// A small purple chip, gold for Lifetime: the plan cards' "Best value",
/// the Settings row's "PLUS" and the app icons' marks.
struct PlusBadge: View {
    let text: Text
    var isGold = false
    /// An SF Symbol before the text: the lock on an icon that isn't yours yet.
    var symbol: String?
    @ScaledMetric(relativeTo: .caption) private var size: CGFloat = 13

    var body: some View {
        HStack(spacing: DS.Space.xs) {
            if let symbol {
                Image(systemName: symbol)
                    .accessibilityHidden(true)
            }
            text
        }
        .font(.system(size: size, weight: .heavy))
        .foregroundStyle(isGold ? PlusPalette.goldInk : PlusPalette.accent)
        .padding(.vertical, DS.Space.xs)
        .padding(.horizontal, 10)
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
