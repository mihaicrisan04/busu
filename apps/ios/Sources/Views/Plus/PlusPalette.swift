import SwiftUI
import UIKit

/// The Busu+ paywall's colours. Busu+ stays purple on Vinerea Verde Fridays,
/// like the app icon: it's the brand, not the day.
enum PlusPalette {
    /// The hero: flat tram purple in both themes.
    static let hero = Color(hex: TransitPalette.lightHex(forRouteType: 0, tone: .purple))
    /// Links, check marks and the maker line: trolleybus purple.
    static let accent = route(11)
    /// The plan CTAs: tram purple, the light one in dark mode.
    static let cta = route(0)
    static let ctaInk = dynamic(light: "FFFFFF", dark: "1B1030")
    static let chip = dynamic(light: "EEE8FA", dark: "2A2238")

    static let goldCard = dynamic(light: "FBF4E3", dark: "211A0E")
    static let goldChip = dynamic(light: "F3E5C0", dark: "3A2E17")
    static let goldInk = dynamic(light: "7A5612", dark: "E6C27A")
    static let goldCTA = dynamic(light: "8F6516", dark: "C9A24A")
    static let goldCTAInk = dynamic(light: "FFFFFF", dark: "2E2108")

    /// The hero's floating controls before the page scrolls under them.
    static let onHero = Color.black.opacity(0.28)

    private static func route(_ type: Int) -> Color {
        Color(TransitPalette.color(forRouteType: type, tone: .purple))
    }

    private static func dynamic(light: String, dark: String) -> Color {
        Color(UIColor { $0.userInterfaceStyle == .dark ? UIColor(Color(hex: dark)) : UIColor(Color(hex: light)) })
    }
}
