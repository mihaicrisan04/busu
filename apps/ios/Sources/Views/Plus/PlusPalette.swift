import SwiftUI
import UIKit

/// The Busu+ paywall's colours. Busu+ stays purple on Vinerea Verde Fridays,
/// like the app icon: it's the brand, not the day.
enum PlusPalette {
    /// The hero: flat deep purple in both themes.
    static let hero = Color(hex: TransitPalette.lightHex(.deep, tone: .purple))
    /// Links, check marks and the maker line: the brand accent, mid purple.
    static let accent = shade(.mid)
    /// The plan CTAs: deep purple, the light one in dark mode.
    static let cta = shade(.deep)
    static let ctaInk = dynamic(light: "FFFFFF", dark: "1B1030")
    static let chip = dynamic(light: "EEE8FA", dark: "2A2238")

    static let goldCard = dynamic(light: "FBF4E3", dark: "211A0E")
    static let goldChip = dynamic(light: "F3E5C0", dark: "3A2E17")
    static let goldInk = dynamic(light: "7A5612", dark: "E6C27A")
    static let goldCTA = dynamic(light: "8F6516", dark: "C9A24A")
    static let goldCTAInk = dynamic(light: "FFFFFF", dark: "2E2108")

    /// The yearly card's bus tickets: CTP's real orange-red stripe on paper,
    /// and the greyed-out rest of a ticket the month doesn't pay for.
    struct Ticket {
        let paper, stripe, dots, print, pattern: Color

        static let paid = Ticket(
            paper: dynamic(light: "FFFFFF", dark: "ECEBE8"),
            stripe: dynamic(light: "EE5A3A", dark: "E8573A"),
            dots: dynamic(light: "9E2C14", dark: "8E2712"),
            print: dynamic(light: "C7C7CC", dark: "B8B8BE"),
            pattern: dynamic(light: "F8C4B4", dark: "EBB5A5")
        )
        static let unpaid = Ticket(
            paper: dynamic(light: "ECECF0", dark: "48484A"),
            stripe: dynamic(light: "C7C7CC", dark: "636366"),
            dots: dynamic(light: "A1A1A6", dark: "7C7C80"),
            print: dynamic(light: "D6D6DB", dark: "5A5A5E"),
            pattern: dynamic(light: "DEDEE3", dark: "58585C")
        )
        /// The hairline that lifts white paper off the white card; dark mode doesn't need it.
        static let edge = Color(UIColor {
            $0.userInterfaceStyle == .dark ? .clear : UIColor(Color(hex: "3C3C43").opacity(0.16))
        })
        static let shadow = Color(UIColor {
            .black.withAlphaComponent($0.userInterfaceStyle == .dark ? 0.4 : 0.12)
        })
    }

    private static func shade(_ shade: TransitShade) -> Color {
        Color(TransitPalette.color(shade, tone: .purple))
    }

    private static func dynamic(light: String, dark: String) -> Color {
        Color(UIColor { $0.userInterfaceStyle == .dark ? UIColor(Color(hex: dark)) : UIColor(Color(hex: light)) })
    }
}
