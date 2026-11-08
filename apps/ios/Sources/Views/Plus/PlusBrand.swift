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

/// A small purple chip, gold for Nașul lui Busu: the plan cards' "Best value"
/// and the Settings row's "PLUS".
struct PlusBadge: View {
    let text: Text
    var isGold = false
    @ScaledMetric(relativeTo: .caption) private var size: CGFloat = 13

    var body: some View {
        text
            .font(.system(size: size, weight: .heavy))
            .foregroundStyle(isGold ? PlusPalette.goldInk : PlusPalette.accent)
            .padding(.vertical, DS.Space.xs)
            .padding(.horizontal, 10)
            .background(isGold ? PlusPalette.goldChip : PlusPalette.chip, in: .rect(cornerRadius: DS.Radii.pill))
    }
}

/// The app icons the paywall shows, by asset name: a new app icon is a change
/// to these names only.
enum PlusIcon: String {
    case purple = "PlusIconPurple"
    case gold = "PlusIconGold"
    case dark = "PlusIconDark"
    case green = "PlusIconGreen"

    var image: Image {
        Image(decorative: rawValue)
    }
}

/// The "made in Cluj" bus over the maker line, two takes to compare: the whole
/// bus from the side, or a band of its windows. Settings → Developer picks.
enum PlusBusArt: String, CaseIterable {
    case side = "PlusMakerBusSide"
    case windows = "PlusMakerBusWindows"

    static let storageKey = "debug.plus.busArt"

    var image: Image {
        Image(decorative: rawValue)
    }
}
