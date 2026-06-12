import Combine
import ConvexMobile
import CoreLocation
import Foundation
import SwiftData

actor SyncManager {
    private let container: ModelContainer
    private let convex: ConvexClient

    private var routesSyncedAt: Date?
    private let routeSyncInterval: TimeInterval = 120

    nonisolated let downloadProgress: DownloadProgress

    init(container: ModelContainer, downloadProgress: DownloadProgress) {
        self.container = container
        convex = ConvexService.shared.client
        self.downloadProgress = downloadProgress
    }

    // MARK: - Routes Sync

    func syncRoutesIfNeeded() async {
        if let lastSync = routesSyncedAt,
           Date().timeIntervalSince(lastSync) < routeSyncInterval {
            return
        }

        await syncRoutes()
    }

    func syncRoutes() async {
        do {
            let routes: [PlainRoute] = try await convex.action("actions:getAllRoutes", with: [:])
            let context = ModelContext(container)

            for route in routes {
                let routeIdToFind = route.routeId
                let descriptor = FetchDescriptor<LocalRoute>(
                    predicate: #Predicate { $0.routeId == routeIdToFind }
                )
                let existing = try context.fetch(descriptor).first

                if let existing {
                    existing.agencyId = route.agencyId
                    existing.shortName = route.routeShortName
                    existing.longName = route.routeLongName
                    existing.routeType = route.routeType
                    existing.routeColor = route.routeColor
                    existing.routeDesc = route.routeDesc
                    existing.lastSyncedAt = Date()
                } else {
                    let local = LocalRoute(
                        routeId: route.routeId,
                        agencyId: route.agencyId,
                        shortName: route.routeShortName,
                        longName: route.routeLongName,
                        routeType: route.routeType,
                        routeColor: route.routeColor,
                        routeDesc: route.routeDesc
                    )
                    context.insert(local)
                }
            }

            try context.save()
            routesSyncedAt = Date()
            print("✅ Synced \(routes.count) routes to SwiftData")
        } catch {
            print("❌ Routes sync failed: \(error)")
        }
    }

    // MARK: - Shape Cache

    func isShapeCached(_ shapeId: String) async -> Bool {
        let context = ModelContext(container)
        let shapeIdToFind = shapeId
        let descriptor = FetchDescriptor<ShapeCacheMetadata>(
            predicate: #Predicate { $0.shapeId == shapeIdToFind }
        )
        return (try? context.fetch(descriptor).first) != nil
    }

    func downloadShape(_ shapeId: String) async -> [CLLocationCoordinate2D] {
        await downloadProgress.setDownloading(shapeId)
        defer { Task { await downloadProgress.clearDownloading() } }

        let shapeIdToFind = shapeId

        do {
            let points: [PlainShapePoint] = try await convex.action(
                "actions:getShapeForTrip",
                with: ["shapeId": shapeId]
            )

            let context = ModelContext(container)

            let deleteDescriptor = FetchDescriptor<LocalShape>(
                predicate: #Predicate { $0.shapeId == shapeIdToFind }
            )
            let existing = try context.fetch(deleteDescriptor)
            for point in existing {
                context.delete(point)
            }

            for point in points {
                let local = LocalShape(
                    shapeId: shapeId,
                    sequence: point.shapePtSequence,
                    latitude: point.shapePtLat,
                    longitude: point.shapePtLon,
                    distTraveled: point.shapeDistTraveled
                )
                context.insert(local)
            }

            let metaDescriptor = FetchDescriptor<ShapeCacheMetadata>(
                predicate: #Predicate { $0.shapeId == shapeIdToFind }
            )
            if let meta = try context.fetch(metaDescriptor).first {
                meta.downloadedAt = Date()
                meta.pointCount = points.count
            } else {
                let meta = ShapeCacheMetadata(shapeId: shapeId, pointCount: points.count)
                context.insert(meta)
            }

            try context.save()
            print("✅ Cached \(points.count) shape points for \(shapeId)")

            return points
                .sorted { $0.shapePtSequence < $1.shapePtSequence }
                .map { $0.coordinate }
        } catch {
            print("❌ Shape download failed: \(error)")
            return []
        }
    }

    func getCachedShape(_ shapeId: String) async -> [CLLocationCoordinate2D] {
        let context = ModelContext(container)
        let shapeIdToFind = shapeId
        var descriptor = FetchDescriptor<LocalShape>(
            predicate: #Predicate { $0.shapeId == shapeIdToFind }
        )
        descriptor.sortBy = [SortDescriptor(\.sequence)]

        guard let points = try? context.fetch(descriptor) else { return [] }
        return points.map { $0.coordinate }
    }

    func getShape(_ shapeId: String) async -> [CLLocationCoordinate2D] {
        if await isShapeCached(shapeId) {
            return await getCachedShape(shapeId)
        }
        return await downloadShape(shapeId)
    }

    // MARK: - Local Routes Query

    func getAllRoutes() async -> [LocalRoute] {
        let context = ModelContext(container)
        var descriptor = FetchDescriptor<LocalRoute>()
        descriptor.sortBy = [SortDescriptor(\.shortName)]
        return (try? context.fetch(descriptor)) ?? []
    }

    func getRoute(byId routeId: Int) async -> LocalRoute? {
        let context = ModelContext(container)
        let routeIdToFind = routeId
        let descriptor = FetchDescriptor<LocalRoute>(
            predicate: #Predicate { $0.routeId == routeIdToFind }
        )
        return try? context.fetch(descriptor).first
    }
}

// MARK: - Download Progress (Observable)

@MainActor
final class DownloadProgress: ObservableObject {
    @Published var downloadingShapeId: String?

    var isDownloading: Bool {
        downloadingShapeId != nil
    }

    func setDownloading(_ shapeId: String) {
        downloadingShapeId = shapeId
    }

    func clearDownloading() {
        downloadingShapeId = nil
    }
}

// MARK: - Plain DTOs for Action Decoding (no ConvexMobile wrappers)

struct PlainRoute: Decodable {
    let _id: String
    let routeId: Int
    let agencyId: Int
    let routeShortName: String
    let routeLongName: String
    let routeType: Int
    let routeColor: String?
    let routeDesc: String?
}

struct PlainShapePoint: Decodable {
    let _id: String
    let shapeId: String
    let shapePtLat: Double
    let shapePtLon: Double
    let shapePtSequence: Int
    let shapeDistTraveled: Double?

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: shapePtLat, longitude: shapePtLon)
    }
}
