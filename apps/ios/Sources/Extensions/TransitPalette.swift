import SwiftUI
import UIKit

/// Cluj transit palette — every mode renders in a shade of purple (the city's
/// colour), overriding the per-route colours from the feed. Shade encodes mode
/// *and* adapts to the theme:
///
/// - **Light theme:** darker purples (deep on white).
/// - **Dark theme:** lighter purples, so dots / lines / badges stay readable on
///   the dark background.
///
/// Ordering is preserved in both themes — tram is the strongest shade, bus the
/// softest. Hexes are starting points, tuned visually; change them here only.
enum TransitPalette {
    /// Light theme — darker purples. Tram (0) deepest, trolleybus (11) mid,
    /// bus (3/default) lightest.
    static func lightHex(forRouteType type: Int) -> String {
        switch type {
        case 0: "4B2E83" // tram
        case 11: "6D44B8" // trolleybus
        default: "9173D6" // bus
        }
    }

    /// Dark theme — lighter purples for readability on dark. Same ordering:
    /// tram strongest, bus softest.
    static func darkHex(forRouteType type: Int) -> String {
        switch type {
        case 0: "A78BEA" // tram
        case 11: "BCA6F0" // trolleybus
        default: "D0C2F7" // bus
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
    /// icon, so trolleybus (11) reuses the bus glyph; the purple shade
    /// distinguishes it.
    static func forRouteType(_ type: Int) -> UIImage? {
        let name = switch type {
        case 0: "tram.fill"
        default: "bus.fill"
        }
        return UIImage(systemName: name)
    }
}

extension UIColor {
    /// Theme-aware: resolves to the light or dark purple for the current trait,
    /// so MapKit overlays and SwiftUI views both follow the active appearance.
    static func forRouteType(_ type: Int) -> UIColor {
        UIColor { trait in
            let hex = trait.userInterfaceStyle == .dark
                ? TransitPalette.darkHex(forRouteType: type)
                : TransitPalette.lightHex(forRouteType: type)
            return UIColor(Color(hex: hex))
        }
    }
}
