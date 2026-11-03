import MapKit

/// The merge step the bus and station layers share: walk the points in a fixed
/// order, and each one not yet taken seeds a group that absorbs every later
/// point within `radius` map points. Seeds end up more than a radius apart, so
/// groups never pile on top of each other.
enum ScreenClustering {
    static func groups<Item>(_ points: [(item: Item, point: MKMapPoint)], radius: Double) -> [[Item]] {
        let radiusSq = radius * radius
        var taken = [Bool](repeating: false, count: points.count)
        var groups: [[Item]] = []
        for i in points.indices where !taken[i] {
            taken[i] = true
            let seed = points[i].point
            var members = [points[i].item]
            for j in points.indices where j > i && !taken[j] {
                let dx = points[j].point.x - seed.x
                let dy = points[j].point.y - seed.y
                if dx * dx + dy * dy <= radiusSq {
                    taken[j] = true
                    members.append(points[j].item)
                }
            }
            groups.append(members)
        }
        return groups
    }

    /// The average in projected map space, so the marker sits visually centred.
    static func centroid(of coordinates: [CLLocationCoordinate2D]) -> CLLocationCoordinate2D {
        var x = 0.0, y = 0.0
        for coordinate in coordinates {
            let point = MKMapPoint(coordinate)
            x += point.x
            y += point.y
        }
        let count = Double(max(coordinates.count, 1))
        return MKMapPoint(x: x / count, y: y / count).coordinate
    }
}
