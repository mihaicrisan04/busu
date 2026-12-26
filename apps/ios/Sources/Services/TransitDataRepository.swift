import Combine
import ConvexMobile
import CoreLocation
import Foundation
import Observation
import SwiftData

/// Observable per property: a screen redraws only for the data it reads, so
/// the bus feed (every ~20s) reaches the map and the open bus, nothing else.
@MainActor @Observable
final class TransitDataRepository {
    // MARK: - Real-Time Data (Convex Subscriptions)

    var vehicles: [Vehicle] = [] {
        didSet {
            let ids = Set(vehicles.map(\.id))
            if ids != vehicleIds {
                vehicleIds = ids
            }
        }
    }

    /// Which buses are out. Changes only when one joins or leaves the feed, so
    /// a screen asking "is this bus still live" or "is any bus out" sits still
    /// while they only move.
    private(set) var vehicleIds: Set<String> = []
    /// When the vehicle subscription first answered this session.
    private(set) var firstVehicleTickAt: Date?
    /// The backend has stayed unreachable past `socketGrace`.
    private var connectionLost = false
    /// The phone has had no network past `networkGrace`.
    private var networkLost = false

    var isOffline: Bool {
        StateOverride.current.forcedStatus.map { $0 == .offline } ?? (connectionLost || networkLost)
    }

    /// The line lists have something to show.
    var hasLines: Bool {
        !routes.isEmpty && !StateOverride.current.withholdsLines
    }

    // MARK: - Local Data (SwiftData)

    var routes: [Route] = []
    var routeMap: [Int: Route] = [:]

    /// All physical stops, behind the map's station layer and station search:
    /// the saved list at launch, downloaded again at most once a day.
    var allStops: [PlainStop] = [] {
        didSet { stopsById = Dictionary(allStops.map { ($0.stopId, $0) }, uniquingKeysWith: { first, _ in first }) }
    }

    /// `allStops` by id, the first of any duplicate.
    private(set) var stopsById: [Int: PlainStop] = [:]

    /// When `allStops` was last downloaded; nil asks for it again.
    @ObservationIgnored private var stopsDownloadedAt: Date?
    /// A stop added, moved or renamed shows within a day.
    private static let stopsMaxAge: TimeInterval = 24 * 60 * 60
    /// The same once the list lacks a station someone opened.
    private static let stopsMaxAgeMissingOne: TimeInterval = 60 * 60

    /// Bumped by every recovery pass. Visible screens key `.task(id:)` on it and
    /// rerun whatever load of theirs failed.
    private(set) var recoveryToken = 0

    let stopsLoad = SharedLoad()
    let routesLoad = SharedLoad()

    // MARK: - Dependencies

    private let reader: ConvexReading
    private let socketState: AnyPublisher<WebSocketState?, Never>
    private let networkPath: AnyPublisher<Bool?, Never>
    private let capture: (Error, String) -> Void
    private let syncManager: SyncManager
    private let shapeCache: ShapeCache
    private let stopCache: StopCache
    @ObservationIgnored private var subscriptionTask: Task<Void, Never>?
    @ObservationIgnored private var connectionWatch: AnyCancellable?
    @ObservationIgnored private var offlineTimer: Task<Void, Never>?
    @ObservationIgnored private var networkWatch: AnyCancellable?
    @ObservationIgnored private var networkTimer: Task<Void, Never>?

    /// Reconnects shorter than this (foregrounding, a cell handover) never read
    /// as offline. The socket's grace is longer: it also covers a backend
    /// restart, while losing the network outright is certain sooner.
    private let socketGrace: Duration
    private let networkGrace: Duration
    private let busesFirstLimit: Duration
    private let now: () -> Date

    init(
        container: ModelContainer,
        reader: ConvexReading = ConvexService.shared,
        socketState: AnyPublisher<WebSocketState?, Never> = ConvexService.shared.socketState.eraseToAnyPublisher(),
        networkPath: AnyPublisher<Bool?, Never> = NetworkPath.shared.isSatisfied.eraseToAnyPublisher(),
        socketGrace: Duration = .seconds(10),
        networkGrace: Duration = .seconds(2),
        busesFirstLimit: Duration = .seconds(5),
        stopCache: StopCache? = nil,
        now: @escaping () -> Date = { .now },
        capture: @escaping (Error, String) -> Void = Telemetry.report
    ) {
        let inMemory = container.configurations.allSatisfy(\.isStoredInMemoryOnly)
        shapeCache = ShapeCache(directory: inMemory ? nil : URL.cachesDirectory.appending(path: "route-geometry-v1"))
        self.stopCache = stopCache ?? StopCache(file: inMemory ? nil : URL.cachesDirectory.appending(path: "stops-v1.json"))
        self.reader = reader
        self.socketState = socketState
        self.networkPath = networkPath
        self.socketGrace = socketGrace
        self.networkGrace = networkGrace
        self.busesFirstLimit = busesFirstLimit
        self.now = now
        self.capture = capture
        syncManager = SyncManager(container: container)
    }

    // MARK: - Lifecycle

    func start() {
        guard subscriptionTask == nil else { return }
        watchConnection()
        watchNetwork()
        startVehicleSubscription()
        Task { await recover() }
    }

    // MARK: - Connection

    /// A reconnect (after a backend restart, a dead zone) reruns whatever failed
    /// while the socket was down.
    func watchConnection() {
        guard connectionWatch == nil else { return }
        connectionWatch = socketState
            .removeDuplicates()
            .receive(on: DispatchQueue.main)
            .sink { [weak self] state in
                guard let self else { return }
                if state == .connected {
                    markOnline()
                    Task { await self.recoverAfterReconnect() }
                } else {
                    armOfflineTimer()
                }
            }
    }

    /// The phone losing its network reads as offline after a short grace. Getting
    /// it back clears that and reruns what failed meanwhile: after a short blip
    /// the socket may never have dropped, so no reconnect would.
    func watchNetwork() {
        guard networkWatch == nil else { return }
        networkWatch = networkPath
            .compactMap { $0 }
            .removeDuplicates()
            .receive(on: DispatchQueue.main)
            .sink { [weak self] satisfied in
                guard let self else { return }
                if !satisfied {
                    armNetworkTimer()
                } else if networkTimer != nil {
                    networkTimer?.cancel()
                    networkTimer = nil
                    networkLost = false
                    Task { await self.recoverAfterReconnect() }
                }
            }
    }

    private func armNetworkTimer() {
        guard networkTimer == nil else { return }
        networkTimer = Task {
            try? await Task.sleep(for: networkGrace)
            guard !Task.isCancelled else { return }
            networkLost = true
        }
    }

    func liveStatus(at now: Date = .now) -> LiveStatus {
        StateOverride.current.forcedStatus ?? LiveStatus.resolve(
            isOffline: isOffline,
            hasVehicles: !vehicleIds.isEmpty,
            firstTickAt: firstVehicleTickAt,
            now: now
        )
    }

    private func markOnline() {
        offlineTimer?.cancel()
        offlineTimer = nil
        connectionLost = false
    }

    private func armOfflineTimer() {
        guard offlineTimer == nil else { return }
        offlineTimer = Task {
            try? await Task.sleep(for: socketGrace)
            guard !Task.isCancelled else { return }
            connectionLost = true
        }
    }

    /// Runs on launch, on foreground and when the websocket reconnects: retries
    /// the reference data that failed or never loaded, joining loads in flight.
    func recover() async {
        recoveryToken += 1
        async let stops: Void = loadAllStops()
        await loadRoutes()
        await stops
    }

    /// A read sent while the old socket was silently dead can still time out after
    /// the reconnect, and the first pass joins it; once it settles, one more pass
    /// asks again over the live socket.
    func recoverAfterReconnect() async {
        await recover()
        guard stopsLoad.state == .failed || routesLoad.state == .failed else { return }
        await recover()
    }

    /// Reads have already retried by now; a cancelled caller no longer cares.
    private func report(_ error: Error, _ context: String) {
        guard !Task.isCancelled else { return }
        capture(error, context)
    }

    // MARK: - Vehicle Subscription

    /// Vehicle subscription start → first buses on the map.
    @ObservationIgnored private var firstBusesTiming: Telemetry.Timing?

    #if DEBUG
        private var frozenFleet: [Vehicle]?

        func freezeMapFleet(_ freeze: Bool) {
            if freeze, frozenFleet == nil {
                frozenFleet = vehicles
            }
            if !freeze, frozenFleet != nil {
                frozenFleet = nil
            }
        }
    #endif

    var mapVehicles: [Vehicle] {
        #if DEBUG
            if let frozenFleet {
                return frozenFleet
            }
        #endif
        return vehicles
    }

    func isLiveOnMap(_ id: String) -> Bool {
        #if DEBUG
            if let frozenFleet {
                return frozenFleet.contains { $0.id == id }
            }
        #endif
        return vehicleIds.contains(id)
    }

    private func startVehicleSubscription() {
        firstBusesTiming = Telemetry.startTiming("first buses on map", operation: "ui.load")
        subscriptionTask = Task {
            await ConvexService.shared.keepSubscribed(
                to: "queries:liveVehicles",
                yielding: [Vehicle].self,
                report: { report($0, "vehicles.subscribe") }
            ) { update in
                #if DEBUG
                    MapPerformance.shared.mark(frozenFleet == nil ? "Vehicle update" : "Vehicle update while frozen")
                #endif
                vehicles = update
                if firstVehicleTickAt == nil {
                    firstVehicleTickAt = .now
                }
                markOnline()
                if !update.isEmpty {
                    firstBusesTiming?.finish()
                    firstBusesTiming = nil
                }
                return true
            }
        }
    }

    // MARK: - Routes (Local)

    /// Cached routes go out first, so a slow or offline sync never hides them.
    func loadRoutes() async {
        await routesLoad.run { [self] in
            if routes.isEmpty {
                await refreshLocalRoutes()
            }
            do {
                let fetched: [PlainRoute] = try await reader.read("actions:getAllRoutes")
                // an empty feed keeps the cache and stays retryable
                guard !fetched.isEmpty else { return false }
                try await syncManager.storeRoutes(fetched)
                await refreshLocalRoutes()
                return true
            } catch {
                report(error, "sync.routes")
                return false
            }
        }
    }

    func refreshLocalRoutes() async {
        let fetched = await syncManager.getAllRoutes()
        routes = fetched
        routeMap = Dictionary(uniqueKeysWithValues: fetched.map { ($0.routeId, $0) })
    }

    func route(for routeId: Int) -> Route? {
        routeMap[routeId]
    }

    // MARK: - All Stops (Map Station Layer)

    /// Downloads the stops when none are saved or the saved ones are a day old. A
    /// failed download leaves them old, so the next recovery asks again.
    func loadAllStops() async {
        await stopsLoad.run(again: !areStopsFresh()) { [self] in
            await showSavedStops()
            if !allStops.isEmpty {
                if areStopsFresh() {
                    return true
                }
                await waitForBuses()
            }
            do {
                let fetched: [PlainStop] = try await reader.read("actions:getAllStops")
                // an empty feed keeps the saved stops and stays retryable
                guard !fetched.isEmpty else { return false }
                // losing over 5% at once is likelier a bad hour upstream than closed
                // stations: that list is an hour from old, so it's soon asked for again
                let looksCut = Double(fetched.count) < Double(allStops.count) * 0.95
                let downloadedAt = looksCut ? now() - Self.stopsMaxAge + Self.stopsMaxAgeMissingOne : now()
                stopsDownloadedAt = downloadedAt
                // the same stops again don't touch the map
                if fetched != allStops {
                    allStops = fetched
                }
                // written even then: an earlier write may have failed
                await stopCache.write(fetched, downloadedAt: downloadedAt)
                return true
            } catch {
                report(error, "stops.fetchAll")
                return false
            }
        }
    }

    /// A station someone opens that the list lacks is newer than the list, so the list
    /// downloads again: at most hourly, as the feed may leave that stop out.
    func refreshStopsIfMissing(_ stopId: Int) async {
        guard stopsById[stopId] == nil else { return }
        await loadAllStops()
        guard stopsById[stopId] == nil, stopsLoad.state == .loaded, !areStopsFresh(for: Self.stopsMaxAgeMissingOne) else { return }
        stopsDownloadedAt = nil
        await loadAllStops()
    }

    /// A download time ahead of now was stamped by a clock since corrected: not fresh.
    private func areStopsFresh(for maxAge: TimeInterval = stopsMaxAge) -> Bool {
        guard let stopsDownloadedAt else { return false }
        return (0 ..< maxAge).contains(now().timeIntervalSince(stopsDownloadedAt))
    }

    /// With saved stops showing, their refresh lets the first buses go ahead:
    /// on a slow link they'd otherwise queue behind its 170 KB.
    private func waitForBuses() async {
        let deadline = ContinuousClock.now + busesFirstLimit
        while firstVehicleTickAt == nil, ContinuousClock.now < deadline {
            try? await Task.sleep(for: .milliseconds(50))
        }
    }

    private func showSavedStops() async {
        guard allStops.isEmpty else { return }
        let saved = await stopCache.read()
        if !saved.isEmpty {
            stopsDownloadedAt = await stopCache.downloadedAt()
            allStops = saved
        }
    }

    // MARK: - Route Bundle (One-Shot Fetch)

    /// nil when the fetch failed.
    func fetchRouteBundle(routeId: Int, tripId: String?, includeShapes: Bool) async -> RouteBundle? {
        var args: [String: ConvexEncodable?] = [
            // routeId is v.number() (float64) server-side — Int64 would encode
            // as a Convex int64 and fail arg validation.
            "routeId": Double(routeId),
            "includeShapes": includeShapes
        ]
        if let tripId {
            args["tripId"] = tripId
        }
        do {
            return try await reader.read("actions:getRouteBundle", with: args)
        } catch {
            report(error, "route.bundle")
            return nil
        }
    }

    // MARK: - Schedule Cache

    /// The line's last fetched timetable, to show while the current one loads
    /// and when it can't.
    func cachedRouteSchedule(routeShortName: String) async -> [PlainSchedule] {
        await syncManager.getCachedSchedule(routeShortName)
    }

    /// The line's current day-split timetable, cached for later. CTP changes
    /// timetables without notice, so this always asks the backend; an empty
    /// result (no published timetable) replaces the cache too. nil when the
    /// fetch failed, so callers keep what they show and retry.
    func fetchRouteSchedule(routeShortName: String) async -> [PlainSchedule]? {
        do {
            let rows: [PlainSchedule] = try await reader.read(
                "actions:getRouteSchedule",
                with: ["routeShortName": routeShortName]
            )
            if !Task.isCancelled {
                await syncManager.cacheSchedule(routeShortName, rows: rows)
            }
            return rows
        } catch {
            report(error, "route.schedule")
            return nil
        }
    }

    /// One service day's rows for every line in a single call — backs the
    /// schedules tab. No cache layer of its own: the tab falls back to the
    /// per-line schedule cache when this fails (nil, e.g. offline).
    func fetchDaySchedules(serviceDay: String) async -> [PlainSchedule]? {
        do {
            return try await reader.read("actions:getDaySchedules", with: ["serviceDay": serviceDay])
        } catch {
            report(error, "schedules.day")
            return nil
        }
    }

    /// Memo for `firstMorningDeparture`, per service morning.
    @ObservationIgnored private var firstDepartureCache: (morning: Date, departure: Departure)?

    /// The first scheduled bus of the next service morning across every line:
    /// the day's full timetable when the backend answers, else whatever lines
    /// are cached locally.
    func firstMorningDeparture(now: Date = .now) async -> Departure? {
        let morning = CityClock.calendar.startOfDay(for: LiveStatus.nextServiceMorning(after: now))
        if let cached = firstDepartureCache, cached.morning == morning {
            return cached.departure
        }
        let serviceDay = ServiceDay(startingOn: morning).rawValue
        var rows = await fetchDaySchedules(serviceDay: serviceDay) ?? []
        if rows.isEmpty {
            rows = await syncManager.getCachedSchedules(serviceDay: serviceDay)
        }
        let departure = LiveStatus.firstDeparture(in: rows, morning: morning, now: now)
        if let departure {
            firstDepartureCache = (morning, departure)
        }
        return departure
    }

    // MARK: - Stop → Routes (Connecting Lines)

    /// Lines serving each stop, route-agnostic and static — cached in memory and
    /// reused across line details (stops are shared between routes). Only the
    /// uncached ids hit the network; the result is the requested subset, or nil
    /// when that lookup failed or the caller was cancelled.
    @ObservationIgnored private var stopRoutesCache: [Int: [ConnectingRoute]] = [:]

    func fetchStopRoutes(stopIds: [Int]) async -> [Int: [ConnectingRoute]]? {
        let missing = stopIds.filter { stopRoutesCache[$0] == nil }
        if !missing.isEmpty {
            do {
                let rows: [PlainStopRoutes] = try await reader.read(
                    "actions:getStopRoutes",
                    with: ["stopIds": missing.map(Double.init)]
                )
                guard !Task.isCancelled else { return nil }
                for row in rows {
                    stopRoutesCache[row.stopId] = row.routes
                }
            } catch {
                report(error, "stops.routes")
                return nil
            }
        }
        return Dictionary(uniqueKeysWithValues: stopIds.compactMap { id in
            stopRoutesCache[id].map { (id, $0) }
        })
    }

    // MARK: - Shape Cache

    @ObservationIgnored private var shapeWrites: [Int: Task<Void, Never>] = [:]

    func cachedShapes(routeId: Int) async -> RouteGeometry {
        await shapeWrites[routeId]?.value
        return await shapeCache.read(routeId: routeId)
    }

    /// The map can use the points as soon as they're ordered. Save complete
    /// bundles in arrival order so an older write can't overwrite a newer one.
    func resolveAndCacheGeometry(for bundle: RouteBundle, cached: RouteGeometry) -> RouteGeometry {
        var geometry: RouteGeometry = [:]
        for shape in bundle.shapes where geometry[shape.shapeId] == nil {
            if shape.points.isEmpty {
                geometry[shape.shapeId] = cached[shape.shapeId]
            } else {
                geometry[shape.shapeId] = shape.points
                    .sorted { $0.shapePtSequence < $1.shapePtSequence }
                    .map(\.coordinate)
            }
        }
        guard !geometry.isEmpty, bundle.shapes.allSatisfy({ !$0.points.isEmpty }),
              Set(bundle.trips.map(\.shapeId)) == Set(geometry.keys) else { return geometry }

        let routeId = bundle.route.routeId
        let previous = shapeWrites[routeId]
        shapeWrites[routeId] = Task(priority: .utility) { [shapeCache, geometry] in
            await previous?.value
            await shapeCache.write(routeId: routeId, geometry: geometry)
        }
        return geometry
    }
}
