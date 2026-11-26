import Foundation

/// A screen in the map's sheet. Stations and lines push onto each other, and
/// the map shows what the top one is about.
enum MapDestination: Hashable {
    case station(PlainStop)
    case line(RouteSelection)

    var station: PlainStop? {
        if case let .station(station) = self {
            station
        } else {
            nil
        }
    }

    var line: RouteSelection? {
        if case let .line(line) = self {
            line
        } else {
            nil
        }
    }

    /// The screen it opens: a line is one screen whichever of its buses is
    /// picked, and a new one when it's opened on a direction.
    var screenID: String {
        switch self {
        case let .station(station): "station-\(station.stopId)"
        case let .line(line): "line-\(line.routeId)-\(line.direction.map(String.init) ?? "")"
        }
    }
}

/// The buses the map draws: the top screen's. A station whose arrivals haven't
/// landed yet keeps what the screen under it showed.
enum MapVehicleFilter: Equatable {
    case all
    case none
    case line(routeId: Int)
    case station(vehicleIds: Set<String>)

    init(hidesVehicles: Bool, path: [MapDestination], stationVehicleIds: [Int: Set<String>]) {
        if hidesVehicles {
            self = .none
            return
        }
        for destination in path.reversed() {
            switch destination {
            case let .line(line):
                self = .line(routeId: line.routeId)
                return
            case let .station(station):
                if let vehicleIds = stationVehicleIds[station.stopId] {
                    self = .station(vehicleIds: vehicleIds)
                    return
                }
            }
        }
        self = .all
    }

    func callAsFunction(_ vehicles: [Vehicle]) -> [Vehicle] {
        switch self {
        case .all: vehicles
        case .none: []
        case let .line(routeId): vehicles.filter { $0.routeId == routeId }
        case let .station(vehicleIds): vehicles.filter { vehicleIds.contains($0.id) }
        }
    }
}
