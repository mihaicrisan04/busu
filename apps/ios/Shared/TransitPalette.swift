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

/// Cluj transit palette — every mode renders in a shade of the brand tone,
/// overriding the per-route colours from the feed. Shade encodes mode *and*
/// adapts to the theme:
///
/// - **Light theme:** darker shades (deep on white).
/// - **Dark theme:** lighter shades, so dots / lines / badges stay readable on
///   the dark background.
///
/// Ordering is preserved in both themes — tram is the strongest shade, bus the
/// softest. Each green matches its purple's luminance, so contrast is the same
/// in either tone. Hexes are the `docs/design.md` tables; change them here only.
enum TransitPalette {
    /// Light theme — darker shades. Tram (0) deepest, trolleybus (11) mid,
    /// bus (3/default) lightest.
    static func lightHex(forRouteType type: Int, tone: BrandTone) -> String {
        switch (tone, type) {
        case (.purple, 0): "4B2E83" // tram
        case (.purple, 11): "6D44B8" // trolleybus
        case (.purple, _): "9173D6" // bus
        case (.green, 0): "154931"
        case (.green, 11): "1F6946"
        case (.green, _): "2B9664"
        }
    }

    /// Dark theme — lighter shades for readability on dark. Same ordering:
    /// tram strongest, bus softest.
    static func darkHex(forRouteType type: Int, tone: BrandTone) -> String {
        switch (tone, type) {
        case (.purple, 0): "A78BEA" // tram
        case (.purple, 11): "BCA6F0" // trolleybus
        case (.purple, _): "D0C2F7" // bus
        case (.green, 0): "33AF75"
        case (.green, 11): "41C889"
        case (.green, _): "83DBB2"
        }
    }
}

extension TransitPalette {
    /// A mode's shade in `tone`, resolving light or dark with the trait it's drawn in.
    static func color(forRouteType type: Int, tone: BrandTone) -> UIColor {
        UIColor { trait in
            let hex = trait.userInterfaceStyle == .dark
                ? darkHex(forRouteType: type, tone: tone)
                : lightHex(forRouteType: type, tone: tone)
            return UIColor(Color(hex: hex))
        }
    }
}
