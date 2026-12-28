import SwiftUI

/// The lines that serve a stop (any direction), from `actions:getStopRoutes`:
/// asked only for stops the phone can't put together from line ids.
struct PlainStopRoutes: Decodable {
    let stopId: Int
    let routes: [ConnectingRoute]
}

/// One line serving a stop — enough to render a coloured, tappable chip.
struct ConnectingRoute: Decodable, Identifiable, Equatable {
    let routeId: Int
    let routeShortName: String
    let routeType: Int

    var id: Int {
        routeId
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: routeShortName)
    }
}
