import SwiftUI
import UIKit

extension BrandTone {
    /// Green all of Friday in Cluj time, purple every other day.
    static func on(_ date: Date, calendar: Calendar = CityClock.calendar) -> BrandTone {
        FridayTrigger.isFriday(date, calendar: calendar) ? .green : .purple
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

    /// Content on a line or brand fill, in the live brand tone.
    static var onBrandFill: Color {
        Color(TransitPalette.onFill(tone: BrandTheme.shared.tone))
    }
}

/// How a GTFS route type reads: tram (0), trolleybus (11), bus otherwise.
enum RouteTypeStyle {
    static func label(_ routeType: Int) -> String {
        switch routeType {
        case 0: String(localized: "Tram")
        case 11: String(localized: "Trolleybus")
        default: String(localized: "Bus")
        }
    }

    /// The mode's SF Symbol. There's no trolleybus glyph, so it wears the bus.
    static func symbol(_ routeType: Int, filled: Bool = true) -> String {
        let name = routeType == 0 ? "tram" : "bus"
        return filled ? "\(name).fill" : name
    }
}

extension UIImage {
    static func forRouteType(_ type: Int) -> UIImage? {
        UIImage(systemName: RouteTypeStyle.symbol(type))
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
        TransitPalette.color(shade, tone: BrandTheme.shared.tone)
    }
}
