import SwiftUI
import UIKit

/// The colour family the app wears: purple, Cluj's colour, or green on
/// Vinerea Verde Fridays, when public transport is free.
enum BrandTone: String, CaseIterable {
    case purple
    case green

    /// Green all of Friday in Cluj time, purple every other day.
    static func on(_ date: Date, calendar: Calendar = FridayTrigger.clujCalendar) -> BrandTone {
        FridayTrigger.isFriday(date, calendar: calendar) ? .green : .purple
    }

    /// The tone worn: today's (or the Developer pin standing in for it), purple
    /// whatever the day when the Friday green is off.
    static func resolve(forced: BrandTone?, greenOnFridays: Bool, today: BrandTone) -> BrandTone {
        greenOnFridays ? forced ?? today : .purple
    }
}

/// The three shades of the brand tone, deepest to softest. Lines pick theirs by
/// `forLine`; the brand accent is the mid one.
enum TransitShade {
    case deep
    case mid
    case soft

    /// Night lines (CTP suffixes them with N: 5N, 25N, 54N) wear the deepest
    /// shade whatever they run on, trams a step lighter, buses and trolleybuses
    /// share the softest.
    static func forLine(routeType: Int, shortName: String) -> TransitShade {
        if isNightLine(shortName) {
            return .deep
        }
        return routeType == 0 ? .mid : .soft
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

extension Color {
    static func forLine(routeType: Int, shortName: String) -> Color {
        Color(UIColor.forLine(routeType: routeType, shortName: shortName))
    }

    /// The single brand accent: tints, links, selected states.
    static var brandAccent: Color {
        Color(UIColor.brandAccent)
    }

    /// The deepest brand shade, for primary buttons and onboarding art.
    static var brandDeep: Color {
        Color(UIColor.transitShade(.deep))
    }
}

extension UIImage {
    /// Mode glyph for a route type — tram vs bus. SF Symbols has no trolleybus
    /// icon, so trolleybus (11) reuses the bus glyph.
    static func forRouteType(_ type: Int) -> UIImage? {
        let name = switch type {
        case 0: "tram.fill"
        default: "bus.fill"
        }
        return UIImage(systemName: name)
    }
}

extension UIColor {
    static func forLine(routeType: Int, shortName: String) -> UIColor {
        transitShade(.forLine(routeType: routeType, shortName: shortName))
    }

    static var brandAccent: UIColor {
        transitShade(.mid)
    }

    /// Resolves to the light or dark hex for the current trait, in the live
    /// brand tone, so MapKit overlays and SwiftUI views both follow the active
    /// appearance.
    static func transitShade(_ shade: TransitShade) -> UIColor {
        let tone = BrandTheme.shared.tone
        return UIColor { trait in
            let hex = trait.userInterfaceStyle == .dark
                ? TransitPalette.darkHex(shade, tone: tone)
                : TransitPalette.lightHex(shade, tone: tone)
            return UIColor(Color(hex: hex))
        }
    }
}
