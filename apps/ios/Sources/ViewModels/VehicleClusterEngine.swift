import CoreLocation
import MapKit

/// One thing the map draws: either a lone vehicle or a grouped cluster.
/// `id` is stable across ticks — a solo keeps its vehicle id, a cluster keeps
/// the id of its lowest-id member — so the renderer can diff and move/animate
/// instead of churning.
enum ClusterItem: Identifiable {
    case vehicle(Vehicle)
    case cluster(id: String, coordinate: CLLocationCoordinate2D, members: [Vehicle])

    var id: String {
        switch self {
        case let .vehicle(vehicle): "v-\(vehicle.id)"
        case let .cluster(id, _, _): id
        }
    }
}

/// Pure, view-free clustering. Distance-based (the canonical Google-Maps-Utils
/// `NonHierarchicalDistanceBasedAlgorithm`): walk the vehicles in a fixed order,
/// and for each one not yet taken, start a cluster and absorb every other vehicle
/// within `clusterRadius` *screen points*. Because the radius is screen-space
/// (converted through the current zoom), the same patch of screen always groups
/// the same way — dense areas collapse when zoomed out, resolve into individuals
/// when zoomed in. Unlike a grid, this guarantees cluster seeds end up more than
/// a radius apart, so bubbles don't pile on top of each other.
///
/// No MapKit auto-clustering, no `clusteringIdentifier`, so there's no
/// MapKit-managed cluster table to race with our coordinate writes — this class
/// is the model step (algorithm), kept fully separate from the renderer.
struct VehicleClusterEngine: Equatable {
    /// Merge distance in screen points zoomed out: two dots whose on-screen
    /// centers fall within this of a cluster seed group together. ~a couple of
    /// dot-widths, so markers that would visually touch collapse.
    var clusterRadius: Double = 76

    /// Merge distance right at the solo cut-off: about one dot-width, so buses
    /// that only nearly touch stop merging on the way in.
    var streetClusterRadius: Double = 44

    /// Zoom levels above the cut-off over which the radius tapers from
    /// `clusterRadius` down to `streetClusterRadius`.
    var radiusTaperZoomLevels: Double = 2

    /// Zoomed in past this (metres of ground per screen point) nothing clusters:
    /// at street level riders want every bus as its own marker even when two
    /// share a stop. 0.8 m/pt is roughly 310 m across a phone, just wider than
    /// the locate button's framing (Mihai picked it on device, 2026-10-28).
    var soloBelowMetersPerPoint: Double = 0.8

    /// How far past the visible rect we still render, as a fraction of the rect
    /// on each edge (0.5 → render a viewport-and-a-half). Keeps clusters stable
    /// as the user pans a little without re-fetching off-screen vehicles.
    var cullMargin: Double = 0.5

    /// - Parameters:
    ///   - vehicles: the snapshot to lay out.
    ///   - mapRect: the map's current `visibleMapRect`.
    ///   - zoomScale: screen points per map point (`mapView.bounds.width /
    ///     visibleMapRect.size.width`) — converts the pt-based `clusterRadius`
    ///     into a map-point distance at the current zoom.
    ///   - selectedId: a vehicle that must stay a solo dot — it's pulled out of
    ///     clustering entirely so the selected bus is never hidden inside a bubble.
    func clusterItems(
        for vehicles: [Vehicle],
        in mapRect: MKMapRect,
        zoomScale: Double,
        selectedId: String? = nil
    ) -> [ClusterItem] {
        guard zoomScale > 0 else { return vehicles.map { .vehicle($0) } }

        // grow the visible rect by the cull margin on every edge
        let pad = mapRect.size.width * cullMargin
        let padY = mapRect.size.height * cullMargin
        let visible = mapRect.insetBy(dx: -pad, dy: -padY)

        // the selected vehicle never clusters — keep it aside and re-add as a solo
        let selected = selectedId.flatMap { id in vehicles.first { $0.id == id } }

        // visible vehicles (minus the selected), projected, in a deterministic
        // (id) order — so the same seeds win every tick and cluster identity stays
        // put (no flicker)
        let points = vehicles
            .filter { $0.id != selectedId && visible.contains(MKMapPoint($0.coordinate)) }
            .sorted { $0.id < $1.id }
            .map { (vehicle: $0, point: MKMapPoint($0.coordinate)) }

        var items: [ClusterItem] = []

        // close enough to read the streets → every bus on its own
        let metersPerPoint = Self.metersPerPoint(in: mapRect, zoomScale: zoomScale)
        if isSolo(atMetersPerPoint: metersPerPoint) {
            items = points.map { .vehicle($0.vehicle) }
            if let selected {
                items.append(.vehicle(selected))
            }
            return items
        }

        // merge distance in map points: a screen distance ÷ the current zoom
        let radius = mergeRadius(atMetersPerPoint: metersPerPoint) / zoomScale
        guard radius > 0 else { return vehicles.map { .vehicle($0) } }
        let radiusSq = radius * radius

        var taken = [Bool](repeating: false, count: points.count)

        for i in points.indices where !taken[i] {
            taken[i] = true
            let seed = points[i].point
            var members = [points[i].vehicle]

            for j in points.indices where j > i && !taken[j] {
                let dx = points[j].point.x - seed.x
                let dy = points[j].point.y - seed.y
                if dx * dx + dy * dy <= radiusSq {
                    taken[j] = true
                    members.append(points[j].vehicle)
                }
            }

            if members.count == 1 {
                items.append(.vehicle(members[0]))
            } else {
                // members are already in id order; key on the lowest (unique
                // across clusters, since each vehicle joins exactly one)
                items.append(.cluster(
                    id: "c-\(members[0].id)",
                    coordinate: Self.centroid(of: members),
                    members: members
                ))
            }
        }

        // the selected bus, always on its own (shown even if it'd otherwise cull,
        // since the map keeps it centered)
        if let selected {
            items.append(.vehicle(selected))
        }
        return items
    }

    /// Ground metres one screen point covers at the centre of `mapRect`.
    static func metersPerPoint(in mapRect: MKMapRect, zoomScale: Double) -> Double {
        let centerLatitude = MKMapPoint(x: mapRect.midX, y: mapRect.midY).coordinate.latitude
        return 1 / (zoomScale * MKMapPointsPerMeterAtLatitude(centerLatitude))
    }

    /// Zoomed in far enough that every bus is its own marker.
    func isSolo(atMetersPerPoint metersPerPoint: Double) -> Bool {
        metersPerPoint < soloBelowMetersPerPoint
    }

    /// The screen-point merge distance at a zoom: `clusterRadius` zoomed out,
    /// easing down to `streetClusterRadius` as the map nears the solo cut-off.
    func mergeRadius(atMetersPerPoint metersPerPoint: Double) -> Double {
        let levelsOut = log2(metersPerPoint / soloBelowMetersPerPoint)
        let progress = min(max(levelsOut / radiusTaperZoomLevels, 0), 1)
        return streetClusterRadius + (clusterRadius - streetClusterRadius) * progress
    }

    private static func centroid(of vehicles: [Vehicle]) -> CLLocationCoordinate2D {
        // average in projected map space so the point sits visually centered
        var x = 0.0, y = 0.0
        for vehicle in vehicles {
            let point = MKMapPoint(vehicle.coordinate)
            x += point.x
            y += point.y
        }
        let count = Double(vehicles.count)
        return MKMapPoint(x: x / count, y: y / count).coordinate
    }
}

extension VehicleClusterEngine {
    /// The engine the map runs. Debug builds take the solo cut-off from
    /// Settings → Developer; Release always runs the shipping one.
    @MainActor static var current: VehicleClusterEngine {
        #if DEBUG
            VehicleClusterEngine(soloBelowMetersPerPoint: DebugOverrides.shared.soloCutoff)
        #else
            VehicleClusterEngine()
        #endif
    }
}
