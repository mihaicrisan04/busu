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
    static func darkHex(forRouteType type: Int, tone: BrandTone, trial: DarkGreenTrial = .shipped) -> String {
        if tone == .green, let hexes = trial.hexes {
            return hexes[type == 0 ? 0 : type == 11 ? 1 : 2]
        }
        return switch (tone, type) {
        case (.purple, 0): "A78BEA" // tram
        case (.purple, 11): "BCA6F0" // trolleybus
        case (.purple, _): "D0C2F7" // bus
        case (.green, 0): "33AF75"
        case (.green, 11): "41C889"
        case (.green, _): "83DBB2"
        }
    }
}

/// Dark-theme green candidates (tram, trolleybus, bus), switched in Settings →
/// Developer until BUSU-74 picks one. Temporary: goes once the shades are chosen.
enum DarkGreenTrial: String, CaseIterable {
    case shipped, twin, sage, jade, mint, eucalyptus

    var hexes: [String]? {
        switch self {
        case .shipped: nil
        case .twin: ["3AB880", "74CA9D", "A1DBBB"]
        case .sage: ["79AD83", "98C19F", "B8D4BC"]
        case .jade: ["49B49B", "62CAB1", "97DCC9"]
        case .mint: ["58BB93", "85CDAD", "AEDFC8"]
        case .eucalyptus: ["78AB97", "98BFAF", "B8D3C7"]
        }
    }
}

extension Color {
    static func forRouteType(_ type: Int) -> Color {
        Color(UIColor.forRouteType(type))
    }
}

extension UIImage {
    /// Mode glyph for a route type — tram vs bus. SF Symbols has no trolleybus
    /// icon, so trolleybus (11) reuses the bus glyph; the shade distinguishes it.
    static func forRouteType(_ type: Int) -> UIImage? {
        let name = switch type {
        case 0: "tram.fill"
        default: "bus.fill"
        }
        return UIImage(systemName: name)
    }
}

extension UIColor {
    /// Resolves to the light or dark shade for the current trait, in the live
    /// brand tone, so MapKit overlays and SwiftUI views both follow the active
    /// appearance.
    static func forRouteType(_ type: Int) -> UIColor {
        let palette = BrandTheme.shared.palette
        return UIColor { trait in
            let hex = trait.userInterfaceStyle == .dark
                ? TransitPalette.darkHex(forRouteType: type, tone: palette.tone, trial: palette.trial)
                : TransitPalette.lightHex(forRouteType: type, tone: palette.tone)
            return UIColor(Color(hex: hex))
        }
    }
}
