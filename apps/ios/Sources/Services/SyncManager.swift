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

    init(container: ModelContainer) {
        self.container = container
        convex = ConvexService.shared.client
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

    func areShapesCached(_ shapeIds: [String]) async -> Bool {
        let context = ModelContext(container)
        for shapeId in shapeIds {
            let shapeIdToFind = shapeId
            let descriptor = FetchDescriptor<ShapeCacheMetadata>(
                predicate: #Predicate { $0.shapeId == shapeIdToFind }
            )
            if (try? context.fetch(descriptor).first) == nil { return false }
        }
        return true
    }

    func cacheShape(_ shapeId: String, points: [PlainShapePoint]) async -> [CLLocationCoordinate2D] {
        let shapeIdToFind = shapeId

        do {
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
        } catch {
            print("❌ Shape caching failed: \(error)")
        }

        return points
            .sorted { $0.shapePtSequence < $1.shapePtSequence }
            .map { $0.coordinate }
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

    // MARK: - Local Routes Query

    func getAllRoutes() async -> [LocalRoute] {
        let context = ModelContext(container)
        var descriptor = FetchDescriptor<LocalRoute>()
        descriptor.sortBy = [SortDescriptor(\.shortName)]
        return (try? context.fetch(descriptor)) ?? []
    }
}
