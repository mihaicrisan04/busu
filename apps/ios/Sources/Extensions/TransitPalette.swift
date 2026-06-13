import SwiftUI
import UIKit

/// Cluj transit palette — every mode renders in a shade of purple (the city's
/// colour), overriding the per-route colours from the feed. Shade encodes mode.
enum TransitPalette {
    /// Tram (0) deepest, trolleybus (11) mid, bus (3) lightest.
    static func hex(forRouteType type: Int) -> String {
        switch type {
        case 0: "4B2E83" // tram
        case 11: "6D44B8" // trolleybus
        default: "9173D6" // bus
        }
    }
}

extension Color {
    static func forRouteType(_ type: Int) -> Color {
        Color(hex: TransitPalette.hex(forRouteType: type))
    }
}

extension UIColor {
    static func forRouteType(_ type: Int) -> UIColor {
        UIColor(Color(hex: TransitPalette.hex(forRouteType: type)))
    }
}
