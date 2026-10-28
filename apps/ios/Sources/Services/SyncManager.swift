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

    /// Bump to drop every cached schedule row on next launch — for when bad
    /// data was cached client-side (v2: pre-fix scraper merged adjacent CSV
    /// cells into entries like "14:5800").
    private static let scheduleCacheVersion = 2

    init(container: ModelContainer) {
        self.container = container
        convex = ConvexService.shared.client
    }

    /// Runs before any schedule-cache read (actor-serialized, so at most once
    /// does work): drops all cached rows when the version moved on.
    private var checkedScheduleCacheVersion = false

    private func purgeStaleScheduleCache() {
        guard !checkedScheduleCacheVersion else { return }
        checkedScheduleCacheVersion = true
        let defaults = UserDefaults.standard
        guard defaults.integer(forKey: "scheduleCacheVersion") < Self.scheduleCacheVersion else { return }
        let context = ModelContext(container)
        try? context.delete(model: LocalSchedule.self)
        try? context.save()
        defaults.set(Self.scheduleCacheVersion, forKey: "scheduleCacheVersion")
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
            guard !routes.isEmpty else { return }
            let context = ModelContext(container)
            let existingById = try Dictionary(
                uniqueKeysWithValues: context.fetch(FetchDescriptor<LocalRoute>()).map { ($0.routeId, $0) }
            )
            let feedIds = Set(routes.map(\.routeId))
            for (routeId, stale) in existingById where !feedIds.contains(routeId) {
                context.delete(stale)
            }

            for route in routes {
                if let existing = existingById[route.routeId] {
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
            Telemetry.report(error, "sync.routes")
        }
    }

    // MARK: - Shape Cache

    /// Shapes are GTFS-stable; refetch after this long so a reshaped route can't
    /// show a stale polyline forever.
    static let shapeCacheTTL: TimeInterval = 30 * 24 * 60 * 60

    /// True only when every shape is cached AND younger than the TTL — a stale
    /// entry triggers a refetch, which re-caches and bumps `downloadedAt`.
    func areShapesFresh(_ shapeIds: [String]) async -> Bool {
        let context = ModelContext(container)
        let oldestAllowed = Date().addingTimeInterval(-Self.shapeCacheTTL)
        for shapeId in shapeIds {
            let shapeIdToFind = shapeId
            let descriptor = FetchDescriptor<ShapeCacheMetadata>(
                predicate: #Predicate { $0.shapeId == shapeIdToFind }
            )
            guard let meta = try? context.fetch(descriptor).first,
                  meta.downloadedAt > oldestAllowed
            else { return false }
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
            Telemetry.report(error, "cache.shape")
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

    // MARK: - Schedule Cache

    /// CTP timetables change seasonally; a week-stale cache is fine and avoids
    /// re-scraping every time a route is opened.
    private let scheduleCacheTTL: TimeInterval = 7 * 24 * 60 * 60

    func isScheduleFresh(_ routeShortName: String) async -> Bool {
        purgeStaleScheduleCache()
        let context = ModelContext(container)
        let name = routeShortName
        let descriptor = FetchDescriptor<LocalSchedule>(
            predicate: #Predicate { $0.routeShortName == name }
        )
        guard let rows = try? context.fetch(descriptor),
              let newest = rows.map(\.cachedAt).max() else { return false }
        return Date().timeIntervalSince(newest) < scheduleCacheTTL
    }

    func cacheSchedule(_ routeShortName: String, rows: [PlainSchedule]) async {
        let name = routeShortName
        do {
            let context = ModelContext(container)

            let existing = try context.fetch(
                FetchDescriptor<LocalSchedule>(
                    predicate: #Predicate { $0.routeShortName == name }
                )
            )
            for row in existing {
                context.delete(row)
            }

            let now = Date()
            for row in rows {
                context.insert(LocalSchedule(
                    routeShortName: row.routeShortName,
                    serviceDay: row.serviceDay,
                    routeLongName: row.routeLongName,
                    serviceName: row.serviceName,
                    serviceStart: row.serviceStart,
                    inStopName: row.inStopName,
                    outStopName: row.outStopName,
                    inDepartures: row.inDepartures,
                    outDepartures: row.outDepartures,
                    cachedAt: now
                ))
            }

            try context.save()
            print("✅ Cached \(rows.count) schedule rows for \(name)")
        } catch {
            Telemetry.report(error, "cache.schedule")
        }
    }

    func getCachedSchedule(_ routeShortName: String) async -> [PlainSchedule] {
        purgeStaleScheduleCache()
        let context = ModelContext(container)
        let name = routeShortName
        let descriptor = FetchDescriptor<LocalSchedule>(
            predicate: #Predicate { $0.routeShortName == name }
        )
        guard let rows = try? context.fetch(descriptor) else { return [] }
        return rows.map { PlainSchedule(local: $0) }
    }

    /// Every cached line's timetable for one service day.
    func getCachedSchedules(serviceDay: String) async -> [PlainSchedule] {
        purgeStaleScheduleCache()
        let context = ModelContext(container)
        let day = serviceDay
        let descriptor = FetchDescriptor<LocalSchedule>(
            predicate: #Predicate { $0.serviceDay == day }
        )
        guard let rows = try? context.fetch(descriptor) else { return [] }
        return rows.map { PlainSchedule(local: $0) }
    }

    // MARK: - Local Routes Query

    func getAllRoutes() async -> [Route] {
        let context = ModelContext(container)
        var descriptor = FetchDescriptor<LocalRoute>()
        descriptor.sortBy = [SortDescriptor(\.shortName)]
        return ((try? context.fetch(descriptor)) ?? []).map(Route.init(local:))
    }
}
