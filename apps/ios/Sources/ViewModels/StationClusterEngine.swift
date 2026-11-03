import MapKit

/// One thing the station layer draws: a lone station or a group of close ones.
/// A group's id names every member, so a group that gains or loses a station is
/// a new marker rather than a stale one.
enum StationItem: Identifiable {
    case station(PlainStop)
    case cluster(id: String, coordinate: CLLocationCoordinate2D, members: [PlainStop])

    var id: String {
        switch self {
        case let .station(stop): "s-\(stop.stopId)"
        case let .cluster(id, _, _): id
        }
    }
}

/// Groups stations whose markers would touch on screen, the way the bus layer
/// does, and lets every station stand alone past the same zoom as the buses.
struct StationClusterEngine: Equatable {
    /// Merge distance in screen points: about a marker and a half, so stations
    /// that would overlap become one.
    var clusterRadius: Double = 26

    /// Zoomed in past this (metres of ground per screen point) every station is
    /// its own marker; the bus layer's cut-off, so both resolve together.
    var soloBelowMetersPerPoint: Double

    /// - Parameters:
    ///   - stations: the stations already culled to the area around the view.
    ///   - zoomScale: screen points per map point at the current zoom.
    ///   - keepingSolo: a station that never joins a group: the one open.
    func items(
        for stations: [PlainStop],
        in mapRect: MKMapRect,
        zoomScale: Double,
        keepingSolo selectedId: Int? = nil
    ) -> [StationItem] {
        let metersPerPoint = VehicleClusterEngine.metersPerPoint(in: mapRect, zoomScale: zoomScale)
        guard zoomScale > 0, metersPerPoint >= soloBelowMetersPerPoint else {
            return stations.map { .station($0) }
        }
        let grouped = stations
            .filter { $0.stopId != selectedId }
            .sorted { $0.stopId < $1.stopId }
            .map { (item: $0, point: MKMapPoint($0.coordinate)) }
        var items = ScreenClustering.groups(grouped, radius: clusterRadius / zoomScale).map { members -> StationItem in
            guard members.count > 1 else { return .station(members[0]) }
            return .cluster(
                id: "sc-" + members.map { String($0.stopId) }.joined(separator: "-"),
                coordinate: ScreenClustering.centroid(of: members.map(\.coordinate)),
                members: members
            )
        }
        if let selected = stations.first(where: { $0.stopId == selectedId }) {
            items.append(.station(selected))
        }
        return items
    }
}
