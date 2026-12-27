@testable import Busu
import Combine
import ConvexMobile
import MapKit
import SwiftData
import SwiftUI
import Testing
import UIKit

/// Mounts the real screens over a synthetic city and counts what a live bus
/// tick, a settled camera and an opening line make them redraw
/// (`RenderProbe`), plus the main-thread time each costs. The budgets fail the
/// build when a change makes a screen redraw for data it doesn't show.
@MainActor @Suite(.serialized)
struct RenderBudgetTests {
    // MARK: - The map with nothing open

    @Test func aBusTickRedrawsOnlyTheMap() async throws {
        let stage = try await Stage()
        defer { stage.close() }
        stage.mount(stage.mapScreen)
        await stage.settle(for: .seconds(2))
        #expect(stage.undrawn("MapScreen", "MapStatusSlot").isEmpty)

        let idle = await stage.measure("map idle, 6 bus ticks") {
            for _ in 0 ..< 6 {
                stage.tick()
                await stage.settle(for: .milliseconds(1100))
            }
        }

        // the map itself has to take the tick; nothing around it does
        #expect(idle.count("MapScreen") == 0, "\(idle.redraws)")
        #expect(idle.count("MapStatusSlot") == 0, "\(idle.redraws)")
        #expect((1 ... 6).contains(idle.count("TransitMapView.update")), "\(idle.redraws)")
    }

    /// The app binds the feed in a task, after the map has first drawn.
    @Test func aMapDrawnBeforeItsFeedIsBoundStillTakesTicks() async throws {
        let stage = try await Stage(bound: false)
        defer { stage.close() }
        stage.mount(stage.mapScreen)
        await stage.settle(for: .seconds(2))

        stage.mapVM.bind(to: stage.repository)
        await stage.settle(for: .seconds(1))
        let ticks = await stage.measure("map bound after it drew, 2 bus ticks") {
            for _ in 0 ..< 2 {
                stage.tick()
                await stage.settle(for: .milliseconds(1100))
            }
        }
        #expect((1 ... 2).contains(ticks.count("TransitMapView.update")), "\(ticks.redraws)")
        let map = try #require(stage.window.firstSubview(of: MKMapView.self))
        #expect(map.annotations.contains { $0 is VehicleAnnotation || $0 is VehicleClusterAnnotation })
    }

    // MARK: - The camera

    @Test func aCameraCommandRunsOnceAndLeavesTheMapToTheFinger() async throws {
        let stage = try await Stage()
        defer { stage.close() }
        stage.mount(stage.mapScreen)
        await stage.settle(for: .seconds(2))
        let map = try #require(stage.window.firstSubview(of: MKMapView.self))

        let north = CLLocationCoordinate2D(latitude: City.center.latitude + 0.03, longitude: City.center.longitude)
        stage.mapVM.moveCamera(to: MKCoordinateRegion(center: north, latitudinalMeters: 2000, longitudinalMeters: 2000))
        await stage.settle(for: .seconds(2))
        #expect(abs(map.region.center.latitude - north.latitude) < 0.002)

        // a pan, as a finger leaves it
        var panned = map.region
        panned.center.longitude += 0.02
        map.setRegion(panned, animated: false)
        await stage.settle(for: .milliseconds(500))
        #expect(abs(stage.mapVM.region.center.longitude - panned.center.longitude) < 0.002)

        // the map redraws for every tick: none of them flies it back
        for _ in 0 ..< 3 {
            stage.tick()
            await stage.settle(for: .milliseconds(1100))
        }
        #expect(abs(map.region.center.longitude - panned.center.longitude) < 0.002)
        #expect(abs(map.region.center.latitude - north.latitude) < 0.002)

        // the same place asked for again is a new command
        stage.mapVM.moveCamera(to: MKCoordinateRegion(center: north, latitudinalMeters: 2000, longitudinalMeters: 2000))
        await stage.settle(for: .seconds(2))
        #expect(abs(map.region.center.longitude - north.longitude) < 0.002)
    }

    // MARK: - A line open in the sheet

    @Test func anotherBusOfTheOpenLineKeepsItsRouteDrawn() async throws {
        let stage = try await Stage()
        defer { stage.close() }
        stage.mount(stage.mapScreen)
        await stage.settle(for: .seconds(2))
        stage.mapVM.selectVehicle(stage.fleet[0])
        await stage.lineLoaded()
        let drawn = stage.mapVM.shownShapes.map(\.coordinates.count)
        #expect(drawn.contains { $0 > 0 })

        // the same line's next bus: the line reloads for it
        stage.mapVM.selectVehicle(stage.fleet[60])
        #expect(stage.mapVM.shownShapes.map(\.coordinates.count) == drawn)
    }

    @Test func anOpenLineSitsStillThroughTicksAndPans() async throws {
        let stage = try await Stage()
        defer { stage.close() }
        stage.mount(stage.mapScreen)
        await stage.settle(for: .seconds(2))

        let opening = await stage.measure("line opens (tap a bus)") {
            stage.mapVM.selectVehicle(stage.fleet[0])
            await stage.lineLoaded()
        }
        // the sheet is up with its line, or the budgets below measure nothing
        #expect(stage.mapVM.details.isComplete)
        #expect(opening.count("RouteSheet") > 0, "\(opening.redraws)")
        #expect(opening.count("MapSheet") > 0, "\(opening.redraws)")
        #expect(opening.count("LineScreen") > 0, "\(opening.redraws)")
        #expect(opening.count("TimetableView") > 0, "\(opening.redraws)")
        // the sheet draws about 4 times to present and once for each of the
        // line's 5 parts (one to spare), never for measuring itself; a fast Mac
        // lands some parts in one frame, a slow CI machine none. The heavy
        // sections under it draw only when theirs lands, the stops only near
        // the screen
        #expect(opening.count("RouteSheet") <= 10, "\(opening.redraws)")
        #expect(opening.count("StopTimelineRow") <= 12, "\(opening.redraws)")
        #expect(opening.count("MapScreen") <= 3, "\(opening.redraws)")

        let ticks = await stage.measure("line open, 6 bus ticks") {
            for _ in 0 ..< 6 {
                stage.tick()
                await stage.settle(for: .milliseconds(1100))
            }
        }
        // the tapped bus moved, so its line follows it: the timetable doesn't
        // (the drums redraw once if the minute turns meanwhile)
        #expect(ticks.count("TimetableView") == 0, "\(ticks.redraws)")
        #expect(ticks.count("DepartureDrums") <= 1, "\(ticks.redraws)")
        #expect(ticks.count("MapScreen") == 0, "\(ticks.redraws)")
        #expect(ticks.count("MapSheet") == 0, "\(ticks.redraws)")

        var rests: Set<Double> = []
        let pans = try await stage.measure("line open, 6 camera moves") {
            let map = try #require(stage.window.firstSubview(of: MKMapView.self))
            for step in 0 ..< 6 {
                var region = map.region
                region.center.longitude += step.isMultiple(of: 2) ? 0.004 : -0.004
                map.setRegion(region, animated: false)
                await stage.settle(for: .milliseconds(450))
                rests.insert(stage.mapVM.region.center.longitude)
            }
        }
        // the view model heard where the camera came to rest
        #expect(rests.count > 1)
        // where the camera rests is the map's business alone
        #expect(pans.count("MapScreen") == 0, "\(pans.redraws)")
        #expect(pans.count("MapSheet") == 0, "\(pans.redraws)")
        #expect(pans.count("LineScreen") == 0, "\(pans.redraws)")
        #expect(pans.count("RouteSheet") == 0, "\(pans.redraws)")
        #expect(pans.count("TransitMapView.update") == 0, "\(pans.redraws)")

        // the SDKs keep writing their own defaults; none of it is the sheet's
        let unrelatedKey = "render-budget.unrelated"
        defer { UserDefaults.standard.removeObject(forKey: unrelatedKey) }
        let writes = await stage.measure("line open, 3 unrelated defaults writes") {
            for step in 0 ..< 3 {
                UserDefaults.standard.set(step, forKey: unrelatedKey)
                await stage.settle(for: .milliseconds(300))
            }
        }
        #expect(writes.count("MapScreen") == 0, "\(writes.redraws)")
        #expect(writes.count("LineScreen") == 0, "\(writes.redraws)")
        #expect(writes.count("RouteSheet") == 0, "\(writes.redraws)")

        // while the Settings toggle still reaches it
        let toggled = await stage.measure("line open, tickets turned off") {
            stage.settings.showsBuyTickets = false
            await stage.settle(for: .milliseconds(500))
        }
        #expect(toggled.count("RouteSheet") > 0, "\(toggled.redraws)")
        #expect(UserDefaults.standard.object(forKey: BuyTicketsSection.shownKey) as? Bool == false)

        stage.mapVM.close()
        await stage.settle(for: .seconds(1))

        // warm: the first open above also paid for the first sheet ever shown
        let cycles = await stage.measure("profile: 8 lines open and close") {
            for bus in stage.fleet[1 ... 8] {
                stage.mapVM.selectVehicle(bus)
                await stage.settle(for: .milliseconds(1300))
                stage.mapVM.close()
                await stage.settle(for: .milliseconds(700))
            }
        }
        #expect(cycles.count("StopTimelineRow") <= 8 * 8, "\(cycles.redraws)")

        guard Stage.isProfiling else { return }
        try await stage.measure("profile: 30 camera moves, zoomed in") {
            let map = try #require(stage.window.firstSubview(of: MKMapView.self))
            map.setRegion(MKCoordinateRegion(center: City.center, latitudinalMeters: 900, longitudinalMeters: 900), animated: false)
            await stage.settle(for: .seconds(1))
            for step in 0 ..< 30 {
                var region = map.region
                region.center.longitude += step.isMultiple(of: 2) ? 0.004 : -0.004
                map.setRegion(region, animated: false)
                await stage.settle(for: .milliseconds(450))
            }
        }
        await stage.measure("profile: 20 bus ticks, zoomed in") {
            for _ in 0 ..< 20 {
                stage.tick()
                await stage.settle(for: .milliseconds(1100))
            }
        }
    }

    // MARK: - A station open in the sheet

    @Test func anOpenStationTakesItsBusesInItsRowsAlone() async throws {
        let stage = try await Stage()
        defer { stage.close() }
        stage.mount(stage.mapScreen)
        await stage.settle(for: .seconds(2))

        let opening = await stage.measure("station opens") {
            stage.mapVM.openStation(City.stops[450], from: .search)
            await stage.settle(for: .seconds(2))
        }
        #expect(opening.count("StationArrivalsSheet") > 0, "\(opening.redraws)")
        #expect(opening.count("StopArrivalsView") > 0, "\(opening.redraws)")
        #expect(opening.count("StopArrivalsView.rows") > 0, "\(opening.redraws)")
        // the map shows the station's buses and its lines
        #expect(stage.mapVM.stationVehicleIds[450] == Set((0 ..< 8).map { "v\($0)" }))
        #expect(stage.mapVM.stationRoutes[450]?.isEmpty == false)

        let updates = await stage.measure("station open, 6 arrival updates") {
            for _ in 0 ..< 6 {
                stage.arrive()
                await stage.settle(for: .milliseconds(1100))
            }
        }
        // the rows take each update (and the clock, every ten seconds); the
        // screen around them and the map's side don't
        #expect((6 ... 8).contains(updates.count("StopArrivalsView.rows")), "\(updates.redraws)")
        #expect(updates.count("StopArrivalsView") == 0, "\(updates.redraws)")
        #expect(updates.count("StationArrivalsSheet") == 0, "\(updates.redraws)")
        #expect(updates.count("MapSheet") == 0, "\(updates.redraws)")
        #expect(updates.count("MapScreen") == 0, "\(updates.redraws)")

        // a bus that left the station leaves the map's set
        stage.arrive(buses: 5)
        await stage.settle(for: .milliseconds(1100))
        #expect(stage.mapVM.stationVehicleIds[450]?.count == 5)

        // Settings turns the station's lines off the map
        UserDefaults.standard.set(false, forKey: StationArrivalsSheet.showsLinesOnMapKey)
        await stage.settle(for: .milliseconds(500))
        #expect(stage.mapVM.stationRoutes[450] == nil)
    }

    // MARK: - Stops refreshed over the saved ones

    @Test func aStationARefreshMovesOrDropsNeverStaysOnTheMap() async throws {
        let stage = try await Stage()
        defer { stage.close() }
        stage.mount(stage.mapScreen)
        await stage.settle(for: .seconds(2))
        let map = try #require(stage.window.firstSubview(of: MKMapView.self))
        map.setRegion(MKCoordinateRegion(center: City.center, latitudinalMeters: 300, longitudinalMeters: 300), animated: false)
        await stage.settle(for: .seconds(1))
        func drawn(_ stopId: Int) -> [StationAnnotation] {
            map.annotations.compactMap { $0 as? StationAnnotation }.filter { $0.stop.stopId == stopId }
        }
        let middle = City.stops[465]
        #expect(drawn(465).map(\.title) == [middle.stopName])

        let moved = PlainStop(
            _id: middle._id, stopId: 465, stopName: "Renamed", stopDesc: nil,
            stopLat: middle.stopLat + 0.0003, stopLon: middle.stopLon, locationType: nil, stopCode: nil
        )
        stage.repository.allStops[465] = moved
        await stage.settle(for: .seconds(1))
        #expect(drawn(465).map(\.title) == ["Renamed"])
        #expect(drawn(465).map(\.coordinate.latitude) == [moved.stopLat])

        stage.repository.allStops.remove(at: 465)
        await stage.settle(for: .seconds(1))
        #expect(drawn(465).isEmpty)
    }

    @Test func linesThatFailedOfflineAreAskedForAgainOnRecoveryAndOnlyThen() async throws {
        let reads = FlakyStopRoutes()
        let stage = try await Stage(reader: reads)
        defer { stage.close() }
        stage.mount(StationSearchView(isActive: false, retaps: 0, onSelect: { _ in }))
        await stage.settle(for: .seconds(1))
        #expect(reads.asked == 1)

        reads.isDown = false
        await stage.repository.recover()
        await stage.settle(for: .seconds(1))
        #expect(reads.asked == 2)

        await stage.repository.recover()
        await stage.settle(for: .seconds(1))
        #expect(reads.asked == 2)
    }

    // MARK: - The other tabs

    @Test func aBusTickLeavesSchedulesAndSearchAlone() async throws {
        let stage = try await Stage()
        defer { stage.close() }
        stage.mount(
            ZStack {
                SchedulesView(onShowLine: { _, _ in }, onShowStation: { _ in })
                SearchView(onShowLine: { _ in }, onShowStation: { _ in }, mode: .constant(.lines))
            }
        )
        await stage.settle(for: .seconds(2))
        #expect(stage.undrawn("SchedulesView", "ScheduleBoard", "SearchView", "StationSearchView").isEmpty)

        let ticks = await stage.measure("schedules + search, 6 bus ticks") {
            for _ in 0 ..< 6 {
                stage.tick()
                await stage.settle(for: .milliseconds(300))
            }
        }
        #expect(ticks.count("SchedulesView") == 0, "\(ticks.redraws)")
        // the board redraws once if the minute turns meanwhile
        #expect(ticks.count("ScheduleBoard") <= 1, "\(ticks.redraws)")
        #expect(ticks.count("SearchView") == 0, "\(ticks.redraws)")
        #expect(ticks.count("StationSearchView") == 0, "\(ticks.redraws)")
    }
}

/// The city's reads, with the lines per station failing until `isDown` clears.
private final class FlakyStopRoutes: ConvexReading {
    var isDown = true
    private(set) var asked = 0

    func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
        if ["actions:getStopRoutes", "actions:getStopRouteIds"].contains(name) {
            asked += 1
            if isDown {
                throw ClientError.ServerError(msg: "down")
            }
        }
        return try await City.Reads().read(name, with: args)
    }
}

// MARK: - Stage

/// The screens' dependencies over a synthetic city, in the test host's window.
@MainActor
private final class Stage {
    let repository: TransitDataRepository
    let favorites: FavoritesManager
    let settings = AppSettings()
    private static let favoritesSuite = "render-budget"
    let favoriteStations = FavoriteStationsStore(defaults: UserDefaults(suiteName: Stage.favoritesSuite))
    let mapVM = MapViewModel()
    let window: UIWindow
    private(set) var fleet = City.fleet(step: 0)
    private var step = 0
    private var hostRoot: UIViewController?
    private var deferredWhatsNew = false
    private var preferences: [String: Any?] = [:]
    private var arrivalFeeds: [AsyncThrowingStream<[StopArrival], Error>.Continuation] = []

    init(bound: Bool = true, reader: ConvexReading = City.Reads()) async throws {
        let schema = Schema([LocalRoute.self, LocalShape.self, ShapeCacheMetadata.self, LocalSchedule.self, FavoriteRoute.self])
        let container = try ModelContainer(
            for: schema,
            configurations: [ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)]
        )
        repository = TransitDataRepository(
            container: container,
            reader: reader,
            socketState: Just(WebSocketState?.none).eraseToAnyPublisher(),
            networkPath: Just(Bool?.none).eraseToAnyPublisher(),
            busesFirstLimit: .zero,
            capture: { _, _ in }
        )
        favorites = FavoritesManager(container: container)
        if bound {
            mapVM.bind(to: repository)
        }
        repository.routes = City.routes
        repository.routeMap = Dictionary(uniqueKeysWithValues: City.routes.map { ($0.routeId, $0) })
        repository.allStops = City.stops
        repository.vehicles = fleet

        var scene: UIWindowScene?
        for _ in 0 ..< 500 where scene == nil {
            scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
            try await Task.sleep(for: .milliseconds(10))
        }
        window = try #require(scene).windows.first ?? UIWindow(windowScene: #require(scene))
    }

    /// The settings a test sets; `close` puts back what the host app had.
    private static let preferenceKeys = [
        StationArrivalsSheet.opensOnLockScreenKey, StationArrivalsSheet.showsLinesOnMapKey, BuyTicketsSection.shownKey
    ]

    var mapScreen: some View {
        MapScreen(mapVM: mapVM, linkedStation: .constant(nil))
    }

    /// Mounts the view as the root of the test host's window (empty under
    /// tests, see `AppLauncher`); `close` puts the host's root back.
    func mount(_ view: some View) {
        hostRoot = window.rootViewController
        // What's New would take the map's place as the screen that presents
        deferredWhatsNew = WhatsNewStore.shared.isDeferredThisLaunch
        WhatsNewStore.shared.isDeferredThisLaunch = true
        // an opened station would start a Live Activity
        preferences = Dictionary(uniqueKeysWithValues: Self.preferenceKeys.map { ($0, UserDefaults.standard.object(forKey: $0)) })
        UserDefaults.standard.set(false, forKey: StationArrivalsSheet.opensOnLockScreenKey)
        UserDefaults.standard.set(true, forKey: StationArrivalsSheet.showsLinesOnMapKey)
        RenderProbe.reset()
        window.rootViewController = UIHostingController(
            rootView: view
                .environment(repository)
                .environmentObject(favorites)
                .environmentObject(settings)
                .environment(favoriteStations)
                .environment(\.stationArrivalsSource, arrivalsSource)
                .fontDesign(.rounded)
        )
        window.makeKeyAndVisible()
    }

    func close() {
        window.rootViewController = hostRoot
        WhatsNewStore.shared.isDeferredThisLaunch = deferredWhatsNew
        for (key, value) in preferences {
            UserDefaults.standard.set(value, forKey: key)
        }
        UserDefaults.standard.removePersistentDomain(forName: Self.favoritesSuite)
        arrivalFeeds.forEach { $0.finish() }
    }

    /// The opened line has everything it loads, and the sheet has settled.
    func lineLoaded() async {
        for _ in 0 ..< 500 where !mapVM.details.isComplete {
            try? await Task.sleep(for: .milliseconds(10))
        }
        await settle(for: .seconds(2))
    }

    /// Every bus moves a little, as a sync of the live feed does.
    func tick() {
        step += 1
        fleet = City.fleet(step: step)
        repository.vehicles = fleet
    }

    /// A station's buses, from `arrive`; no timetable under them.
    private var arrivalsSource: StationArrivalsSource {
        StationArrivalsSource(
            arrivals: { [weak self] _ in
                AsyncThrowingStream { feed in
                    Task { @MainActor in
                        guard let self else { return feed.finish() }
                        self.arrivalFeeds.append(feed)
                        feed.yield(City.arrivals(step: self.step))
                    }
                }
            },
            timetable: { _ in [] }
        )
    }

    /// Every bus heading to the open station is a minute nearer, as a sync brings.
    func arrive(buses: Int = 8) {
        step += 1
        arrivalFeeds.forEach { $0.yield(City.arrivals(step: step, buses: buses)) }
    }

    func settle(for duration: Duration) async {
        try? await Task.sleep(for: duration)
        await quiet()
    }

    /// Until nothing has redrawn for a moment, so a slow machine never lets
    /// one step's work land in the next reading.
    private func quiet() async {
        var last = RenderProbe.counts
        var stillFor = 0
        for _ in 0 ..< 100 where stillFor < 6 {
            try? await Task.sleep(for: .milliseconds(50))
            stillFor = RenderProbe.counts == last ? stillFor + 1 : 0
            last = RenderProbe.counts
        }
    }

    /// The probes that haven't fired since the mount: a budget of zero on one
    /// of these would pass for a view that isn't there.
    func undrawn(_ probes: String...) -> [String] {
        probes.filter { RenderProbe.counts[$0, default: 0] == 0 }
    }

    /// Runs `scenario` and reports what it redrew and how long the main
    /// thread worked for it.
    /// `BUSU_RENDER_PROFILE` names a file each scenario writes its name to as
    /// it starts, for a sampler to wait on, and turns the long scenarios on.
    static let profileMarker = ProcessInfo.processInfo.environment["BUSU_RENDER_PROFILE"]
    static var isProfiling: Bool {
        profileMarker != nil
    }

    @discardableResult
    func measure(_ name: String, _ scenario: () async throws -> Void) async rethrows -> Reading {
        if let marker = Self.profileMarker {
            try? name.write(toFile: marker, atomically: true, encoding: .utf8)
        }
        RenderProbe.reset()
        let meter = MainThreadMeter()
        try await scenario()
        let reading = Reading(name: name, counts: RenderProbe.counts, busy: meter.stop())
        reading.report()
        return reading
    }
}

private struct Reading {
    let name: String
    let counts: [String: Int]
    let busy: MainThreadMeter.Result

    func count(_ probe: String) -> Int {
        counts[probe, default: 0]
    }

    /// Every probe's count, for a failed budget to say what did redraw.
    var redraws: String {
        counts.sorted { $0.key < $1.key }.map { "\($0.key)=\($0.value)" }.joined(separator: " ")
    }

    /// One line per scenario in the test log, and appended to
    /// `$BUSU_RENDER_REPORT` when set (the simulator shares the Mac's disk).
    func report() {
        let line = String(
            format: "RENDER | %@ | busy %.0f ms | longest %.1f ms | over 16ms: %d | %@",
            name, busy.total * 1000, busy.longest * 1000, busy.slow, redraws
        )
        print(line)
        guard let path = ProcessInfo.processInfo.environment["BUSU_RENDER_REPORT"],
              let data = (line + "\n").data(using: .utf8) else { return }
        if let handle = FileHandle(forWritingAtPath: path) {
            handle.seekToEndOfFile()
            handle.write(data)
            try? handle.close()
        } else {
            FileManager.default.createFile(atPath: path, contents: data)
        }
    }
}

/// How long the main run loop spent working rather than waiting: each stretch
/// between waking and going back to sleep. One past a frame is a dropped frame.
@MainActor
private final class MainThreadMeter {
    struct Result {
        var total: TimeInterval = 0
        var longest: TimeInterval = 0
        var slow = 0
    }

    private var result = Result()
    private var wokeAt: CFAbsoluteTime?
    private var observer: CFRunLoopObserver?

    init() {
        let activities: CFRunLoopActivity = [.afterWaiting, .beforeWaiting]
        observer = CFRunLoopObserverCreateWithHandler(nil, activities.rawValue, true, 0) { [weak self] _, activity in
            MainActor.assumeIsolated {
                guard let self else { return }
                if activity == .afterWaiting {
                    self.wokeAt = CFAbsoluteTimeGetCurrent()
                } else if let woke = self.wokeAt {
                    let worked = CFAbsoluteTimeGetCurrent() - woke
                    self.result.total += worked
                    self.result.longest = max(self.result.longest, worked)
                    if worked > 1.0 / 60 {
                        self.result.slow += 1
                    }
                    self.wokeAt = nil
                }
            }
        }
        CFRunLoopAddObserver(CFRunLoopGetMain(), observer, .commonModes)
    }

    func stop() -> Result {
        if let observer {
            CFRunLoopRemoveObserver(CFRunLoopGetMain(), observer, .commonModes)
        }
        observer = nil
        return result
    }
}

// MARK: - The synthetic city

/// Cluj-sized: 300 buses on 60 lines over 900 stops, laid out around the centre.
private enum City {
    static let center = CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236)

    static let routes: [Route] = (1 ... 60).map {
        Route(routeId: $0, shortName: "\($0)", longName: "Line \($0)", routeType: $0 % 7 == 0 ? 0 : 3)
    }

    static let stops: [PlainStop] = (0 ..< 900).map { index in
        PlainStop(
            _id: "s\(index)", stopId: index, stopName: "Stop \(index)", stopDesc: nil,
            stopLat: center.latitude + Double(index / 30 - 15) * 0.002,
            stopLon: center.longitude + Double(index % 30 - 15) * 0.003,
            locationType: nil, stopCode: nil
        )
    }

    static func fleet(step: Int) -> [Vehicle] {
        (0 ..< 300).map { index in
            let routeId = index % 60 + 1
            let drift = Double(step) * 0.0002
            return Vehicle(
                _id: "v\(index)", label: nil,
                latitude: center.latitude + Double(index / 20 - 7) * 0.004 + drift,
                longitude: center.longitude + Double(index % 20 - 10) * 0.005 + drift,
                timestamp: "2026-12-07T10:00:\(String(format: "%02d", step % 60))Z", speed: nil,
                routeId: routeId, tripId: "\(routeId)_0", routeShortName: "\(routeId)", routeColor: nil,
                routeType: routeId % 7 == 0 ? 0 : 3, wheelchairAccessible: nil, bikeAccessible: nil
            )
        }
    }

    /// Eight lines' next buses at a station.
    static func arrivals(step: Int, buses: Int = 8) -> [StopArrival] {
        (0 ..< buses).map { index in
            StopArrival(
                vehicleId: "v\(index)", label: nil, routeId: index + 1, routeShortName: "\(index + 1)", routeType: 3,
                routeColor: nil, tripId: "\(index + 1)_0", headsign: "End 0",
                etaMinutes: max(1, 20 + index * 3 - step), stopsAway: 9, positionAt: Date.now.timeIntervalSince1970 * 1000
            )
        }
    }

    /// Answers the reads a line's screen makes.
    struct Reads: ConvexReading {
        func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
            let json: String
            switch name {
            case "actions:getRouteBundle":
                json = bundle(routeId: Int(args["routeId"] as? Double ?? 1), tripId: args["tripId"] as? String)
            case "actions:getRouteSchedule":
                json = schedule(args["routeShortName"] as? String ?? "1")
            case "actions:getStopRouteIds":
                json = stopRouteIds(args["stopIds"] as? [Double] ?? [])
            case "actions:getStopRoutes":
                json = stopRoutes(args["stopIds"] as? [Double] ?? [])
            default:
                json = "[]"
            }
            return try JSONDecoder().decode(T.self, from: Data(json.utf8))
        }

        private func bundle(routeId: Int, tripId: String?) -> String {
            let direction = tripId?.hasSuffix("_1") == true ? 1 : 0
            let trips = [0, 1].map { trip(routeId: routeId, direction: $0) }
            let stops = (0 ..< 24).map { index -> String in
                let stopId = routeId * 100 + direction * 50 + index
                let lat = center.latitude + Double(index - 12) * 0.002
                let lon = center.longitude + Double(index - 12) * 0.003 * (direction == 0 ? 1 : -1)
                return #"{"_id":"st\#(stopId)","stopId":\#(stopId),"stopName":"Stop \#(stopId)","stopLat":\#(lat),"stopLon":\#(lon),"sequence":\#(index)}"#
            }
            let shapes = [0, 1].map { dir -> String in
                let points = (0 ..< 240).map { index -> String in
                    let lat = center.latitude + Double(index - 120) * 0.0002
                    let lon = center.longitude + Double(index - 120) * 0.0003 * (dir == 0 ? 1 : -1)
                    return #"{"_id":"p\#(dir)_\#(index)","shapeId":"\#(routeId)_\#(dir)","shapePtLat":\#(lat),"shapePtLon":\#(lon),"shapePtSequence":\#(index)}"#
                }
                return #"{"tripId":"\#(routeId)_\#(dir)","directionId":\#(dir),"shapeId":"\#(routeId)_\#(dir)","points":[\#(points.joined(separator: ","))]}"#
            }
            let route = #"{"_id":"r\#(routeId)","routeId":\#(routeId),"agencyId":2,"routeShortName":"\#(routeId)","routeLongName":"Line \#(routeId)","routeType":3}"#
            return #"{"route":\#(route),"trips":[\#(trips.joined(separator: ","))],"activeTrip":\#(trips[direction]),"shapes":[\#(shapes.joined(separator: ","))],"stops":[\#(stops.joined(separator: ","))]}"#
        }

        private func trip(routeId: Int, direction: Int) -> String {
            #"{"_id":"t\#(routeId)_\#(direction)","routeId":\#(routeId),"tripId":"\#(routeId)_\#(direction)","tripHeadsign":"End \#(direction)","directionId":\#(direction),"shapeId":"\#(routeId)_\#(direction)"}"#
        }

        private func schedule(_ shortName: String) -> String {
            let departures = (5 ..< 23).flatMap { hour in
                stride(from: 0, to: 60, by: 12).map { String(format: "\"%02d:%02d\"", hour, $0) }
            }.joined(separator: ",")
            let rows = ["lv", "s", "d"].map { day in
                #"{"_id":"sc\#(shortName)\#(day)","routeShortName":"\#(shortName)","serviceDay":"\#(day)","routeLongName":"A - B","serviceName":"\#(day)","serviceStart":"02.11.2026","inStopName":"End 1","outStopName":"End 0","inDepartures":[\#(departures)],"outDepartures":[\#(departures)]}"#
            }
            return "[\(rows.joined(separator: ","))]"
        }

        private func stopRouteIds(_ stopIds: [Double]) -> String {
            "[\(stopIds.map { "[\($0),1,2,3,4]" }.joined(separator: ","))]"
        }

        private func stopRoutes(_ stopIds: [Double]) -> String {
            let rows = stopIds.map { stopId in
                let routes = (1 ... 4).map { #"{"routeId":\#($0),"routeShortName":"\#($0)","routeType":3}"# }
                return #"{"stopId":\#(Int(stopId)),"routes":[\#(routes.joined(separator: ","))]}"#
            }
            return "[\(rows.joined(separator: ","))]"
        }
    }
}
