import SwiftUI
import UIKit

/// The colour family the app wears: purple, Cluj's colour, or green on
/// Vinerea Verde Fridays, when public transport is free.
enum BrandTone: String, CaseIterable, Codable {
    case purple
    case green

    /// The tone worn: today's (or the Developer pin standing in for it), purple
    /// whatever the day when the Friday green is off.
    static func resolve(forced: BrandTone?, greenOnFridays: Bool, today: BrandTone) -> BrandTone {
        greenOnFridays ? forced ?? today : .purple
    }
}

/// The three shades of the brand tone, deepest to softest. Lines pick theirs by
/// `forLine`; the brand accent is the mid one.
enum TransitShade: CaseIterable {
    case deep
    case mid
    case soft

    /// Night lines (CTP suffixes them with N: 5N, 25N, 54N) wear the deepest
    /// shade whatever they run on, trams a step lighter, buses and trolleybuses
    /// share the softest.
    static func forLine(routeType: Int, shortName: String) -> TransitShade {
        isNightLine(shortName) ? .deep : forMode(routeType)
    }

    /// A mode's shade where no line is named: trams mid, the rest soft.
    static func forMode(_ routeType: Int) -> TransitShade {
        routeType == 0 ? .mid : .soft
    }

    /// A digit then N at the end (runs on every map tick, so no regex).
    private static func isNightLine(_ shortName: String) -> Bool {
        let chars = shortName.suffix(2)
        return chars.count == 2 && chars.first?.isNumber == true && chars.last?.uppercased() == "N"
    }
}

/// Cluj transit palette — every line renders in a shade of the brand tone,
/// overriding the per-route colours from the feed. The set flips by theme:
/// darker shades on light, lighter ones on dark, ordering preserved. Each green
/// matches its purple's luminance, so contrast is the same in either tone.
/// Hexes are the `docs/design.md` tables; change them here only.
enum TransitPalette {
    static func lightHex(_ shade: TransitShade, tone: BrandTone) -> String {
        switch (tone, shade) {
        case (.purple, .deep): "4B2E83"
        case (.purple, .mid): "6D44B8"
        case (.purple, .soft): "9173D6"
        case (.green, .deep): "154931"
        case (.green, .mid): "1F6946"
        case (.green, .soft): "2B9664"
        }
    }

    static func darkHex(_ shade: TransitShade, tone: BrandTone) -> String {
        switch (tone, shade) {
        case (.purple, .deep): "A78BEA"
        case (.purple, .mid): "BCA6F0"
        case (.purple, .soft): "D0C2F7"
        case (.green, .deep): "33AF75"
        case (.green, .mid): "41C889"
        case (.green, .soft): "83DBB2"
        }
    }
}

extension TransitPalette {
    /// Near-black in the tone's hue, for content on the dark theme's light
    /// shades, where white loses contrast.
    static func inkHex(tone: BrandTone) -> String {
        switch tone {
        case .purple: "1B1030"
        case .green: "0B2217"
        }
    }

    /// Glyphs and text on a filled shade: white in light, ink in dark.
    static func onFill(tone: BrandTone) -> UIColor {
        UIColor { trait in
            trait.userInterfaceStyle == .dark ? UIColor(Color(hex: inkHex(tone: tone))) : .white
        }
    }

    /// A shade in `tone`, resolving light or dark with the trait it's drawn in.
    static func color(_ shade: TransitShade, tone: BrandTone) -> UIColor {
        colors[tone]![shade]!
    }

    /// Every shade parsed once: lines resolve theirs on every map tick.
    private static let colors: [BrandTone: [TransitShade: UIColor]] = Dictionary(
        uniqueKeysWithValues: BrandTone.allCases.map { tone in
            let shades = TransitShade.allCases.map { shade in
                let light = UIColor(Color(hex: lightHex(shade, tone: tone)))
                let dark = UIColor(Color(hex: darkHex(shade, tone: tone)))
                return (shade, UIColor { $0.userInterfaceStyle == .dark ? dark : light })
            }
            return (tone, Dictionary(uniqueKeysWithValues: shades))
        }
    )
}
