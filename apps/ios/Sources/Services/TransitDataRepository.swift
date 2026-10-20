import Combine
import ConvexMobile
import CoreLocation
import Foundation
import SwiftData

@MainActor
final class TransitDataRepository: ObservableObject {
    // MARK: - Real-Time Data (Convex Subscriptions)

    @Published var vehicles: [Vehicle] = []

    // MARK: - Local Data (SwiftData)

    @Published var routes: [Route] = []
    @Published var routeMap: [Int: Route] = [:]

    /// All physical stops, fetched once per session — backs the map's station
    /// layer. Static reference data; an in-memory cache is enough.
    @Published var allStops: [PlainStop] = []

    // MARK: - Dependencies

    private let convex: ConvexClient
    private let syncManager: SyncManager
    private var subscriptionTask: Task<Void, Never>?

    init(container: ModelContainer) {
        convex = ConvexService.shared.client
        syncManager = SyncManager(container: container)
    }

    // MARK: - Lifecycle

    func start() {
        startVehicleSubscription()
        Task {
            await syncManager.syncRoutesIfNeeded()
            await refreshLocalRoutes()
        }
        Task { await loadAllStops() }
    }

    func stop() {
        subscriptionTask?.cancel()
        subscriptionTask = nil
    }

    // MARK: - Vehicle Subscription

    /// Launch → first buses on the map: the wait every session starts with.
    private var firstBusesTiming: Telemetry.Timing?

    private func startVehicleSubscription() {
        firstBusesTiming = Telemetry.startTiming("first buses on map", operation: "ui.load")
        subscriptionTask = Task {
            while !Task.isCancelled {
                do {
                    for try await update in convex
                        .subscribe(to: "queries:liveVehicles", yielding: [Vehicle].self)
                        .values {
                        vehicles = update
                        if !update.isEmpty {
                            firstBusesTiming?.finish()
                            firstBusesTiming = nil
                        }
                    }
                } catch {
                    Telemetry.report(error, "vehicles.subscribe")
                }
                guard !Task.isCancelled else { break }
                try? await Task.sleep(for: .seconds(2))
            }
        }
    }

    // MARK: - Routes (Local)

    func refreshLocalRoutes() async {
        let fetched = await syncManager.getAllRoutes()
        routes = fetched
        routeMap = Dictionary(uniqueKeysWithValues: fetched.map { ($0.routeId, $0) })
    }

    func route(for routeId: Int) -> Route? {
        routeMap[routeId]
    }

    // MARK: - All Stops (Map Station Layer)

    func loadAllStops() async {
        guard allStops.isEmpty else { return }
        do {
            allStops = try await convex.action("actions:getAllStops", with: [:])
        } catch {
            Telemetry.report(error, "stops.fetchAll")
        }
    }

    // MARK: - Route Bundle (One-Shot Fetch)

    func fetchRouteBundle(routeId: Int, tripId: String?, includeShapes: Bool) async -> RouteBundle? {
        do {
            var args: [String: ConvexEncodable?] = [
                // routeId is v.number() (float64) server-side — Int64 would encode
                // as a Convex int64 and fail arg validation.
                "routeId": Double(routeId),
                "includeShapes": includeShapes
            ]
            if let tripId {
                args["tripId"] = tripId
            }
            return try await convex.action("actions:getRouteBundle", with: args)
        } catch {
            Telemetry.report(error, "route.bundle")
            return nil
        }
    }

    // MARK: - Schedule (Cached, Like Shapes)

    /// Day-split timetable for a line. Cache-first with a weekly TTL; on a
    /// network failure or empty result, falls back to whatever is cached
    /// (possibly stale, possibly empty for lines CTP doesn't publish).
    func fetchRouteSchedule(routeShortName: String) async -> [PlainSchedule] {
        if await syncManager.isScheduleFresh(routeShortName) {
            return await syncManager.getCachedSchedule(routeShortName)
        }
        do {
            let rows: [PlainSchedule] = try await convex.action(
                "actions:getRouteSchedule",
                with: ["routeShortName": routeShortName]
            )
            if rows.isEmpty {
                return await syncManager.getCachedSchedule(routeShortName)
            }
            await syncManager.cacheSchedule(routeShortName, rows: rows)
            return rows
        } catch {
            Telemetry.report(error, "route.schedule")
            return await syncManager.getCachedSchedule(routeShortName)
        }
    }

    /// One service day's rows for every line in a single call — backs the
    /// schedules tab. No cache layer of its own: the tab falls back to the
    /// per-line schedule cache when this fails (offline).
    func fetchDaySchedules(serviceDay: String) async -> [PlainSchedule] {
        do {
            return try await convex.action(
                "actions:getDaySchedules",
                with: ["serviceDay": serviceDay]
            )
        } catch {
            Telemetry.report(error, "schedules.day")
            return []
        }
    }

    // MARK: - Stop → Routes (Connecting Lines)

    /// Lines serving each stop, route-agnostic and static — cached in memory and
    /// reused across line details (stops are shared between routes). Only the
    /// uncached ids hit the network; the result is the requested subset.
    private var stopRoutesCache: [Int: [ConnectingRoute]] = [:]

    func fetchStopRoutes(stopIds: [Int]) async -> [Int: [ConnectingRoute]] {
        let missing = stopIds.filter { stopRoutesCache[$0] == nil }
        if !missing.isEmpty {
            do {
                let rows: [PlainStopRoutes] = try await convex.action(
                    "actions:getStopRoutes",
                    with: ["stopIds": missing.map(Double.init)]
                )
                for row in rows {
                    stopRoutesCache[row.stopId] = row.routes
                }
            } catch {
                Telemetry.report(error, "stops.routes")
            }
        }
        return Dictionary(uniqueKeysWithValues: stopIds.compactMap { id in
            stopRoutesCache[id].map { (id, $0) }
        })
    }

    // MARK: - Shape Cache

    func areShapesFresh(_ shapeIds: [String]) async -> Bool {
        await syncManager.areShapesFresh(shapeIds)
    }

    func getCachedShape(_ shapeId: String) async -> [CLLocationCoordinate2D] {
        await syncManager.getCachedShape(shapeId)
    }

    func cacheShape(_ shapeId: String, points: [PlainShapePoint]) async -> [CLLocationCoordinate2D] {
        await syncManager.cacheShape(shapeId, points: points)
    }
}
