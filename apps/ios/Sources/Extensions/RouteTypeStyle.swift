import SwiftUI
import UIKit

extension BrandTone {
    /// Green all of Friday in Cluj time, purple every other day.
    static func on(_ date: Date, calendar: Calendar = FridayTrigger.clujCalendar) -> BrandTone {
        FridayTrigger.isFriday(date, calendar: calendar) ? .green : .purple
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
        TransitPalette.color(forRouteType: type, tone: BrandTheme.shared.tone)
    }
}
