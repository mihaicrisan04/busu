import SwiftUI
import UIKit

extension BrandTone {
    /// Green all of Friday in Cluj time, purple every other day.
    static func on(_ date: Date, calendar: Calendar = FridayTrigger.clujCalendar) -> BrandTone {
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

    /// Content on a `forRouteType` fill, in the live brand tone.
    static var onBrandFill: Color {
        Color(TransitPalette.onFill(tone: BrandTheme.shared.tone))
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
        TransitPalette.color(shade, tone: BrandTheme.shared.tone)
    }
}
