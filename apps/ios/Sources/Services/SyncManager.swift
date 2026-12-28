import Foundation
import SwiftData

actor SyncManager {
    private let container: ModelContainer

    /// Bump to drop every cached schedule row on next launch — for when bad
    /// data was cached client-side (v2: pre-fix scraper merged adjacent CSV
    /// cells into entries like "14:5800").
    private static let scheduleCacheVersion = 2

    init(container: ModelContainer) {
        self.container = container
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

    /// Mirrors the fetched feed into SwiftData. An empty feed leaves the cache alone.
    func storeRoutes(_ routes: [PlainRoute]) throws {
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
    }

    // MARK: - Schedule Cache

    func cacheSchedule(_ routeShortName: String, rows: [PlainSchedule]) async {
        let name = routeShortName
        replaceSchedules(FetchDescriptor(predicate: #Predicate { $0.routeShortName == name }), with: rows)
    }

    /// Replaces the whole cache with every line's timetable.
    func cacheAllSchedules(_ rows: [PlainSchedule]) async {
        replaceSchedules(FetchDescriptor(), with: rows)
    }

    private func replaceSchedules(_ replaced: FetchDescriptor<LocalSchedule>, with rows: [PlainSchedule]) {
        purgeStaleScheduleCache()
        do {
            let context = ModelContext(container)
            for row in try context.fetch(replaced) {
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

    /// Every cached line's timetable.
    func getCachedSchedules() async -> [PlainSchedule] {
        purgeStaleScheduleCache()
        guard let rows = try? ModelContext(container).fetch(FetchDescriptor<LocalSchedule>()) else { return [] }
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
