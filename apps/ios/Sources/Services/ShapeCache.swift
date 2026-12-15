import CoreLocation
import Foundation

/// One atomic file per route. Older builds still own the original SwiftData
/// shape tables, so switching builds never requires a store migration.
actor ShapeCache {
    private struct Entry: Codable {
        let downloadedAt: Date
        let shapes: [String: [Double]]
    }

    private static let lifetime: TimeInterval = 30 * 24 * 60 * 60
    private let directory: URL?
    private var memory: [Int: Data] = [:]

    init(directory: URL?) {
        self.directory = directory
    }

    func read(routeId: Int, now: Date = .now) -> RouteGeometry {
        let data: Data?
        if let directory {
            data = try? Data(contentsOf: directory.appending(path: "\(routeId).json"))
        } else {
            data = memory[routeId]
        }
        guard let data, let entry = try? JSONDecoder().decode(Entry.self, from: data),
              now.timeIntervalSince(entry.downloadedAt) < Self.lifetime else { return [:] }

        var geometry: RouteGeometry = [:]
        for (id, values) in entry.shapes {
            guard !values.isEmpty, values.count.isMultiple(of: 2) else { return [:] }
            geometry[id] = stride(from: 0, to: values.count, by: 2).map {
                CLLocationCoordinate2D(latitude: values[$0], longitude: values[$0 + 1])
            }
        }
        return geometry
    }

    func write(routeId: Int, geometry: RouteGeometry) {
        let shapes = geometry.mapValues { points in
            var values: [Double] = []
            values.reserveCapacity(points.count * 2)
            for point in points {
                values.append(point.latitude)
                values.append(point.longitude)
            }
            return values
        }
        do {
            let data = try JSONEncoder().encode(Entry(downloadedAt: .now, shapes: shapes))
            if let directory {
                try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
                try data.write(to: directory.appending(path: "\(routeId).json"), options: .atomic)
            } else {
                memory[routeId] = data
            }
        } catch {
            Telemetry.report(error, "cache.shape")
        }
    }
}
