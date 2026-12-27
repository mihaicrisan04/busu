import CoreLocation
import Foundation
import MapKit
import Observation
import SwiftUI

/// A line picked on the map, with the bus it was picked by when there is one.
/// Carries enough identity (from the enriched vehicle or the route) to render
/// the sheet header instantly, before the bundle arrives.
struct RouteSelection: Hashable, Identifiable {
    let routeId: Int
    let shortName: String
    let routeType: Int
    let tappedVehicleId: String?
    let tripId: String?
    /// The direction to open on, as a Schedules row was showing it. Nil: the
    /// direction the line's bundle leads with.
    let direction: Int?

    /// identity is the route — selecting a different vehicle of the same line
    /// updates content in place rather than re-presenting the sheet.
    var id: Int {
        routeId
    }

    init(vehicle: Vehicle) {
        routeId = vehicle.routeId
        shortName = vehicle.routeShortName
        routeType = vehicle.routeType
        tappedVehicleId = vehicle.id
        tripId = vehicle.tripId
        direction = nil
    }

    init(route: Route, direction: Int? = nil) {
        routeId = route.routeId
        shortName = route.shortName
        routeType = route.routeType
        tappedVehicleId = nil
        tripId = nil
        self.direction = direction
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: shortName)
    }

    var typeLabel: String {
        RouteTypeStyle.label(routeType)
    }
}

/// One direction's drawable polyline. `isActive` is the direction currently shown
/// in the sheet (full opacity); the other is dimmed underneath.
struct RouteShape {
    let coordinates: [CLLocationCoordinate2D]
    let isActive: Bool
    let directionId: Int

    func showing(_ direction: Int) -> RouteShape {
        RouteShape(coordinates: coordinates, isActive: directionId == direction, directionId: directionId)
    }
}

/// A line's details as far as they have loaded: what its screen shows.
struct LineDetails {
    /// The direction the line's screen shows: the one it opened on, then each flip.
    var direction: Int?
    var bundle: RouteBundle?
    var shapes: [RouteShape] = []
    var stops: [PlainStopWithTime] = []
    var directionStops: [Int: [PlainStopWithTime]] = [:]
    var stopRoutes: [Int: [ConnectingRoute]] = [:]
    var schedule: [PlainSchedule] = []
    var isLoading = true
    /// Parts that failed to load: recovery reruns just those.
    var stopRoutesFailed = false
    var scheduleFailed = false
    var shapesFailed = false

    /// Nothing failed or is still on its way: good to show again as it is.
    var isComplete: Bool {
        bundle != nil && !isLoading && !stopRoutes.isEmpty && !stopRoutesFailed && !scheduleFailed && !shapesFailed
    }
}

/// Where the map should fly to. Each one is a new command: the map runs it
/// once, however often its screen redraws.
struct CameraMove {
    let id: Int
    let region: MKCoordinateRegion
}

@MainActor @Observable
final class MapViewModel {
    /// The screens stacked in the map's sheet, root first. Empty: no sheet.
    private(set) var path: [MapDestination] = []
    /// The live buses heading to each station in the path, as its screen reports them.
    private(set) var stationVehicleIds: [Int: Set<String>] = [:]
    /// The routes of each open station's lines, while Settings has them on.
    private(set) var stationRoutes: [Int: [StationRoute]] = [:]
    /// The details of `loadedLine`: the last line that was on top of the path.
    /// They outlive the sheet, so it closes with its content.
    private(set) var details = LineDetails()
    /// The latest camera command; nil until the first one.
    private(set) var cameraMove: CameraMove?
    /// Where the camera rests: the map reports it after every pan and zoom.
    /// Not observed, so panning redraws nothing.
    @ObservationIgnored var region = MKCoordinateRegion(
        center: City.center,
        span: MKCoordinateSpan(latitudeDelta: 0.05, longitudeDelta: 0.05)
    )

    func moveCamera(to region: MKCoordinateRegion) {
        self.region = region
        cameraMove = CameraMove(id: (cameraMove?.id ?? 0) + 1, region: region)
    }

    /// Height of a line's peek: its header plus the ticket tiles when they're
    /// on, as the sheet measured them. 220 until the first measurement.
    private(set) var linePeekHeight: CGFloat = 220

    /// The top screen's peek: a line's as measured, a station's the pill. The
    /// last screen shown keeps it while the sheet closes.
    private var peekHeight: CGFloat {
        peeksAsPill ? SheetPill.detent : linePeekHeight
    }

    private var peeksAsPill = false

    /// The sheet's smallest detent: leaves the map above it in view.
    var lowDetent: PresentationDetent {
        .height(peekHeight)
    }

    /// The map's size: the share the peeking sheet covers, and the shape that
    /// decides how much latitude a region shows.
    @ObservationIgnored var mapSize: CGSize = .zero

    /// Detent of the map's sheet: each newly opened screen sets where it starts.
    var routeDetent: PresentationDetent = .medium

    /// One gentle auto-center on the user per launch (gated on a Cluj fix).
    @ObservationIgnored var didAutoCenterOnUser = false

    /// Observed: a map drawn before the feed is bound redraws once it is.
    private weak var repository: TransitDataRepository?
    private let routeShapes = StationRouteShapes()
    @ObservationIgnored private var stationRouteLoads: [Int: Task<Void, Never>] = [:]
    @ObservationIgnored private var loadTask: Task<Void, Never>?
    /// What a load leaves failed is asked for again by itself after each of
    /// these waits, before recovery has to. An opened line starts with all of them.
    private let retryDelays: [Duration]
    @ObservationIgnored private var retryDelaysLeft: [Duration] = []
    @ObservationIgnored private var laterRetry: Task<Void, Never>?
    /// Fit the region to the full route shape when it loads, even if the line
    /// has live vehicles.
    @ObservationIgnored private var fitToShapeOnLoad = false
    private var loadedLine: RouteSelection?
    /// Lines left for another, as they were: their screens keep their content
    /// and come back without a reload.
    private var covered: [RouteSelection: LineDetails] = [:]
    /// Every screen under the top one, with the camera it was left at: restored
    /// when it's on top again.
    @ObservationIgnored private var leftCameras: [LeftCamera] = []

    private struct LeftCamera {
        let screen: MapDestination
        let region: MKCoordinateRegion
    }

    init(retryDelays: [Duration] = [.seconds(1), .seconds(3)]) {
        self.retryDelays = retryDelays
    }

    func bind(to repository: TransitDataRepository) {
        self.repository = repository
    }

    /// The line on top of the path: the one the map draws.
    var selection: RouteSelection? {
        path.last?.line
    }

    /// The station on top of the path: its map pin shows the active state.
    var selectedStopId: Int? {
        path.last?.station?.stopId
    }

    var vehicles: [Vehicle] {
        let filter = MapVehicleFilter(
            hidesVehicles: StateOverride.current.hidesVehicles, path: path, stationVehicleIds: stationVehicleIds
        )
        return filter(repository?.mapVehicles ?? [])
    }

    /// The station on top's lines, faint behind its buses.
    var shownStationRoutes: [StationRoute] {
        selectedStopId.flatMap { stationRoutes[$0] } ?? []
    }

    /// The top line's polylines and stops; none while a station is on top.
    var shownShapes: [RouteShape] {
        selection == nil ? [] : details.shapes
    }

    var shownStops: [PlainStopWithTime] {
        selection == nil ? [] : details.stops
    }

    /// The bus of the topmost line opened by one: still followed while a
    /// station covers its line.
    var followedVehicleId: String? {
        path.last { $0.line?.tappedVehicleId != nil }?.line?.tappedVehicleId
    }

    /// The followed bus's minutes to each stop still ahead of it. Live while
    /// a station covers the bus's line, so the line sheet under it holds its
    /// numbers.
    private var busStopMinutes: (vehicleId: String, minutes: [Int: Int])?

    /// Minutes until the bus of the line on top reaches each stop still ahead
    /// of it, ready before any stop's label opens so it comes up at its full
    /// width.
    var routeStopMinutes: [Int: Int] {
        stopMinutes(of: selection?.tappedVehicleId)
    }

    /// `vehicleId`'s minutes to each stop still ahead of it, by stop id; none
    /// for a bus that isn't the followed one.
    func stopMinutes(of vehicleId: String?) -> [Int: Int] {
        busStopMinutes.flatMap { $0.vehicleId == vehicleId ? $0.minutes : nil } ?? [:]
    }

    /// Keep `busStopMinutes` on the followed bus's live estimates: the
    /// backend's, the ones the station sheet a label opens shows. Like that
    /// sheet, a dropped feed keeps its last answer until it's back.
    func followTappedBus(_ source: BusStopEtasSource) async {
        busStopMinutes = nil
        guard let vehicleId = followedVehicleId else { return }
        guard MapProbe.options.live else { return }
        var resubscribe = Resubscribe()
        while !Task.isCancelled {
            do {
                for try await etas in source.etas(vehicleId) {
                    // an answer already on its way for the bus before
                    guard !Task.isCancelled else { return }
                    resubscribe.received()
                    let minutes = Dictionary(etas.map { ($0.stopId, $0.etaMinutes) }, uniquingKeysWith: min)
                    busStopMinutes = (vehicleId, minutes)
                }
            } catch {
                if resubscribe.failed() {
                    Telemetry.report(error, "map.busStopEtas")
                }
            }
            guard !Task.isCancelled else { break }
            try? await Task.sleep(for: resubscribe.delay)
            resubscribe.waited()
        }
    }

    func details(for line: RouteSelection) -> LineDetails {
        line == loadedLine ? details : covered[line] ?? LineDetails()
    }

    /// Trip ids running the direction the sheet is showing — the map grays out
    /// every other bus on the line. Empty (nothing grayed) until the bundle
    /// arrives or when nothing is selected.
    var activeDirectionTripIds: Set<String> {
        guard selection != nil, let bundle = details.bundle, let dir = details.direction else { return [] }
        return Set(bundle.trips.filter { $0.directionId == dir }.map(\.tripId))
    }

    /// Live row for the tapped vehicle — keeps speed fresh, disappears
    /// gracefully if the vehicle goes out of service mid-selection.
    var selectedVehicle: Vehicle? {
        guard let id = selection?.tappedVehicleId else { return nil }
        return repository?.mapVehicles.first { $0.id == id }
    }

    // MARK: - Path

    /// A bus tapped on the map or in a station's rows: its line on top of
    /// what's open, centred on the bus.
    func selectVehicle(_ vehicle: Vehicle) {
        showLine(RouteSelection(vehicle: vehicle), from: .map)
        center(on: vehicle.coordinate)
    }

    /// A bus in a station's rows: that bus, or its line once it has left the feed.
    func selectArrival(_ arrival: StopArrival) {
        if let vehicle = repository?.mapVehicles.first(where: { $0.id == arrival.vehicleId }) {
            selectVehicle(vehicle)
        } else if let route = repository?.route(for: arrival.routeId) {
            pushLine(route)
        }
    }

    /// A line from off the map (Search, Schedules): alone, on the direction it
    /// was picked on, with no bus chosen and the map fitted to its whole
    /// polyline, never zoomed in on one vehicle or end of the route.
    func openLine(_ route: Route, direction: Int? = nil, from origin: AnalyticsEvent.LineViewOrigin) {
        show(RouteSelection(route: route, direction: direction), on: [], from: origin)
        fitToShape()
    }

    /// A connecting line: on top of what's open, fitted like `openLine`.
    func pushLine(_ route: Route) {
        showLine(RouteSelection(route: route), from: .map)
        fitToShape()
    }

    /// A station's pin tapped on the map: on top of a line (back returns to
    /// it), in place of a station (pin after pin doesn't stack up). The pin is
    /// already in view, so the camera stays.
    func selectStation(_ station: PlainStop) {
        let under = selectedStopId == nil ? path : Array(path.dropLast())
        show(station, on: under, from: .mapStation)
    }

    /// One of a line's stops: on top of what's open, centred.
    func pushStation(_ station: PlainStop, from origin: AnalyticsEvent.StopViewOrigin) {
        show(station, on: path, from: origin)
        center(on: station)
    }

    /// A station from off the map (Search, Favorites, a widget): alone, centred.
    func openStation(_ station: PlainStop, from origin: AnalyticsEvent.StopViewOrigin) {
        show(station, on: [], from: origin)
        center(on: station)
    }

    private func show(_ station: PlainStop, on under: [MapDestination], from origin: AnalyticsEvent.StopViewOrigin) {
        guard path != under + [.station(station)] else { return }
        setPath(under + [.station(station)])
        Telemetry.track(.stopViewed(from: origin))
        AppTips.stationWasOpened()
        if let repository {
            Task { await repository.refreshStopsIfMissing(station.stopId) }
        }
    }

    /// A starred station can arrive before the stops that locate it.
    private func center(on station: PlainStop) {
        if station.isLocated {
            center(on: station.coordinate)
        }
    }

    func pop() {
        setPath(Array(path.dropLast()))
    }

    func close() {
        setPath([])
    }

    /// The screens above the root, as the sheet's navigation stack has them
    /// after a back swipe.
    func setPushed(_ pushed: [MapDestination]) {
        guard let root = path.first else { return }
        setPath([root] + pushed)
    }

    /// A station's screen got its live arrivals.
    func stationVehiclesChanged(_ vehicleIds: Set<String>, at stopId: Int) {
        let isOpen = path.contains { $0.station?.stopId == stopId }
        guard isOpen, stationVehicleIds[stopId] != vehicleIds else { return }
        stationVehicleIds[stopId] = vehicleIds
    }

    /// A station's screen has new lines, or none when Settings has their
    /// routes off.
    func stationLinesChanged(_ lines: Set<StationRouteKey>, at stopId: Int) {
        guard path.contains(where: { $0.station?.stopId == stopId }), let repository else { return }
        stationRouteLoads[stopId]?.cancel()
        guard !lines.isEmpty else {
            stationRoutes[stopId] = nil
            return
        }
        stationRouteLoads[stopId] = Task {
            let routes = await routeShapes.routes(for: lines, from: repository)
            let isOpen = path.contains { $0.station?.stopId == stopId }
            guard !Task.isCancelled, isOpen, stationRoutes[stopId] != routes else { return }
            stationRoutes[stopId] = routes
        }
    }

    /// On top of what's open; another bus of the line already on top takes its place.
    private func showLine(_ line: RouteSelection, from origin: AnalyticsEvent.LineViewOrigin) {
        show(line, on: Array(selection?.id == line.id ? path.dropLast() : path[...]), from: origin)
    }

    /// Counted once per line opened, not per bus of it picked or each time a
    /// screen pushed over it comes off.
    private func show(_ line: RouteSelection, on under: [MapDestination], from origin: AnalyticsEvent.LineViewOrigin) {
        let isNew = selection?.id != line.id
        setPath(under + [.line(line)])
        if isNew {
            Telemetry.track(.lineViewed(line: line.shortName, from: origin, liveBus: line.tappedVehicleId != nil))
            AppTips.lineWasOpened()
        }
    }

    /// Every change to the path: the camera each covered screen is left at,
    /// the detent the new top can rest on, and the top line's details.
    private func setPath(_ new: [MapDestination]) {
        let old = path
        guard new != old else { return }
        #if DEBUG
            MapPerformance.shared.pathChanged(to: new.last)
        #endif
        let isPop = !new.isEmpty && new.count < old.count && old.starts(with: new)
        let wasPeeking = !old.isEmpty && routeDetent == lowDetent
        let returning = isPop ? leftCameras[new.count - 1].region : nil
        // screens still covered keep their camera; one just covered gets this one
        leftCameras = new.dropLast().enumerated().map { depth, screen in
            leftCameras.indices.contains(depth) && leftCameras[depth].screen == screen
                ? leftCameras[depth]
                : LeftCamera(screen: screen, region: region)
        }

        path = new
        forgetClosedStations()
        covered = covered.filter { line, _ in old.contains(.line(line)) || new.contains(.line(line)) }

        // a screen newly on top opens at medium; coming back to one, or another
        // bus of the line on top, keeps a peeking sheet at the new top's peek.
        // A closing sheet keeps its shape as it slides away.
        if let top = new.last {
            peeksAsPill = top.station != nil
            if !isPop, !Self.isSameScreen(top, old.last) {
                routeDetent = .medium
            } else if wasPeeking {
                routeDetent = lowDetent
            }
        }

        switch new.last {
        case let .line(line):
            if line != loadedLine || old.isEmpty {
                retryDelaysLeft = retryDelays
                load(line)
            } else {
                // back on top: what failed while it was covered
                retryFailedLoads()
            }
        case .station:
            break
        case nil:
            loadTask?.cancel()
            loadTask = nil
            laterRetry?.cancel()
            covered = [:]
        }

        if let returning {
            // a line covered before its shape loaded was never framed
            if fitToShapeOnLoad, selection != nil {
                fitToShape()
            } else {
                moveCamera(to: returning)
            }
        }
    }

    /// Stations no longer in the path take their buses and routes with them.
    private func forgetClosedStations() {
        let open = Set(path.compactMap(\.station?.stopId))
        stationVehicleIds = stationVehicleIds.filter { open.contains($0.key) }
        stationRoutes = stationRoutes.filter { open.contains($0.key) }
        for (stopId, load) in stationRouteLoads where !open.contains(stopId) {
            load.cancel()
            stationRouteLoads[stopId] = nil
        }
    }

    /// The same line (whichever of its buses) or the same station.
    private static func isSameScreen(_ lhs: MapDestination?, _ rhs: MapDestination?) -> Bool {
        switch (lhs, rhs) {
        case let (.line(lhs)?, .line(rhs)?): lhs.id == rhs.id
        case let (.station(lhs)?, .station(rhs)?): lhs.stopId == rhs.stopId
        default: false
        }
    }

    /// The sheet re-measured its peek. A sheet resting there moves with it, so
    /// the detent selection never points at a detent that's no longer offered.
    func linePeekHeightChanged(_ height: CGFloat) {
        guard abs(height - linePeekHeight) >= 1 else { return }
        let wasPeeking = routeDetent == lowDetent
        linePeekHeight = height
        if wasPeeking {
            routeDetent = lowDetent
        }
    }

    /// The sheet moved to another detent: the visible map strip changed size,
    /// so re-frame the line in focus for it.
    func detentChanged() {
        guard selection != nil else { return }
        reframeCurrentFocus()
    }

    /// Frames the whole line: now, or once its shape loads.
    private func fitToShape() {
        fitToShapeOnLoad = details.isLoading
        if !details.isLoading {
            reframeCurrentFocus()
        }
    }

    /// Centre/fit the top line for the visible strip: the tapped bus, else the
    /// whole route.
    private func reframeCurrentFocus() {
        if let vehicle = selectedVehicle {
            center(on: vehicle.coordinate)
        } else {
            let active = (details.shapes.first(where: \.isActive) ?? details.shapes.first)?.coordinates ?? []
            if !active.isEmpty {
                fitRegion(to: active)
            }
        }
    }

    /// The sheet toggled direction — highlight that direction's polyline + draw its
    /// stops on the map (both are already loaded, so no fetch).
    func selectDirection(_ dir: Int) {
        details.direction = dir
        details.shapes = details.shapes.map { $0.showing(dir) }
        if let stops = details.directionStops[dir] {
            details.stops = stops
        }
    }

    /// Recovery: rerun the selected line's loads that failed, in place, keeping
    /// whatever already loaded on screen.
    func retryFailedLoads() {
        laterRetry?.cancel()
        guard let selection, loadTask == nil, hasFailedLoads else { return }
        let bundle = details.bundle
        let retrySchedule = details.scheduleFailed
        let retryShapes = details.shapesFailed
        let retryConnections = bundle.map { details.stopRoutesFailed || !missingDirections(of: $0, for: selection).isEmpty } ?? true
        details.isLoading = bundle == nil
        loadTask = Task {
            if retrySchedule {
                await loadSchedule(for: selection)
            }
            if let bundle {
                if retryShapes {
                    await loadShapePoints(for: selection)
                }
                await loadOtherDirections(of: bundle, for: selection)
            } else {
                await loadDetails(for: selection)
                if isCurrent(selection) {
                    details.isLoading = false
                }
            }
            if retryConnections {
                await loadStopRoutes(for: selection)
            }
            finishLoad(of: selection)
        }
    }

    /// Something of the top line is still missing once its load has ended.
    private var hasFailedLoads: Bool {
        guard let selection else { return false }
        guard let bundle = details.bundle else { return true }
        return details.scheduleFailed || details.shapesFailed || details.stopRoutesFailed
            || !missingDirections(of: bundle, for: selection).isEmpty
    }

    /// A failed load is usually a slow moment on the backend: `line` asks again
    /// shortly, without waiting for a reconnect.
    private func retryLater(_ line: RouteSelection) {
        guard repository != nil, selection == line, hasFailedLoads, !retryDelaysLeft.isEmpty else { return }
        let delay = retryDelaysLeft.removeFirst()
        laterRetry = Task {
            try? await Task.sleep(for: delay)
            guard !Task.isCancelled else { return }
            retryFailedLoads()
        }
    }

    // MARK: - Details Loading

    /// Puts `line`'s details on screen: the ones it was left with when another
    /// line covered it, or a fresh load.
    private func load(_ line: RouteSelection) {
        loadTask?.cancel()
        loadTask = nil
        laterRetry?.cancel()
        fitToShapeOnLoad = false
        // another bus of the line, or the line opened again: its route stays drawn through the reload
        let sameLine = loadedLine?.routeId == line.routeId ? details : nil
        if let loadedLine, loadedLine != line {
            covered[loadedLine] = details
        }
        loadedLine = line
        if let kept = covered[line], kept.isComplete {
            MapProbe.mark("Reused line details")
            details = kept
            return
        }
        // a direction flipped before this line was covered survives the reload
        let direction = covered[line]?.direction ?? line.direction
        // a bus's direction isn't in the feed: the bundle already loaded for its line knows its trip's
        let drawnDirection = direction ?? sameLine?.bundle?.trips.first { $0.tripId == line.tripId }?.directionId
        let drawnShapes = sameLine?.shapes ?? []
        details = LineDetails(
            direction: direction,
            shapes: drawnDirection.map { direction in drawnShapes.map { $0.showing(direction) } } ?? drawnShapes
        )

        loadTask = Task {
            async let scheduleLoad: Void = loadSchedule(for: line)
            await loadDetails(for: line)
            await scheduleLoad
            if isCurrent(line) {
                details.isLoading = false
            }
            await loadStopRoutes(for: line)
            finishLoad(of: line)
        }
    }

    /// A cancelled load was already replaced by a new selection.
    private func finishLoad(of line: RouteSelection) {
        guard !Task.isCancelled else { return }
        loadTask = nil
        retryLater(line)
    }

    /// A load's result still belongs on screen: not cancelled, same line.
    private func isCurrent(_ selection: RouteSelection) -> Bool {
        !Task.isCancelled && loadedLine == selection
    }

    /// Loads the line's timetable alongside the bundle (independent of it, so it
    /// still loads if the bundle fails): the cached one first, then the current
    /// one. A failed fetch keeps the cached rows on screen and stays retryable.
    private func loadSchedule(for selection: RouteSelection) async {
        guard let repository else { return }
        if details.schedule.isEmpty {
            let cached = await repository.cachedRouteSchedule(routeShortName: selection.shortName)
            guard isCurrent(selection) else { return }
            MapProbe.mark(cached.isEmpty ? "Schedule cache miss" : "Schedule cache hit")
            details.schedule = cached
        }
        let rows = await repository.fetchRouteSchedule(routeShortName: selection.shortName)
        guard isCurrent(selection) else { return }
        MapProbe.mark(rows == nil ? "Schedule failed" : "Schedule received")
        if let rows {
            details.schedule = rows
        }
        details.scheduleFailed = rows == nil
    }

    private func loadDetails(for selection: RouteSelection) async {
        guard let repository else { return }

        let tripId = selection.tripId

        MapProbe.mark("Load route")
        let cached = await repository.cachedShapes(routeId: selection.routeId)
        guard isCurrent(selection) else { return }
        let includePoints = cached.isEmpty

        MapProbe.mark(includePoints ? "Shape cache miss" : "Shape cache hit")
        guard let bundle = await repository.fetchRouteBundle(
            routeId: selection.routeId,
            tripId: tripId,
            includeShapes: includePoints
        ), isCurrent(selection) else { return }

        MapProbe.mark("Bundle received")
        details.bundle = bundle
        if let activeDir = bundle.activeTrip?.directionId {
            details.directionStops[activeDir] = bundle.stops
        }
        // a timetable direction GTFS doesn't run falls back to the active trip's
        if details.direction.map({ direction in !bundle.trips.contains { $0.directionId == direction } }) ?? true {
            details.direction = bundle.activeTrip?.directionId
        }
        details.stops = details.direction.flatMap { details.directionStops[$0] } ?? []

        let shapes = resolveShapes(from: bundle, cached: cached)
        MapProbe.mark("Shapes resolved")
        details.shapes = shapes

        // The server may have changed shape IDs since the last full bundle.
        if !includePoints, shapes.contains(where: { $0.coordinates.isEmpty }) {
            await loadShapePoints(for: selection)
            guard isCurrent(selection) else { return }
        }

        // a station pushed on top meanwhile keeps the camera
        if self.selection == selection, fitToShapeOnLoad || (selection.tappedVehicleId == nil && vehicles.isEmpty) {
            let active = (details.shapes.first(where: \.isActive) ?? details.shapes.first)?.coordinates ?? []
            if !active.isEmpty {
                fitRegion(to: active)
            }
            fitToShapeOnLoad = false
        }

        await loadOtherDirections(of: bundle, for: selection)
    }

    /// The line's polylines with their points, keeping the direction the sheet shows.
    private func loadShapePoints(for selection: RouteSelection) async {
        guard let repository else { return }
        guard let refetched = await repository.fetchRouteBundle(
            routeId: selection.routeId,
            tripId: selection.tripId,
            includeShapes: true
        ), isCurrent(selection) else {
            if isCurrent(selection) {
                details.shapesFailed = true
            }
            return
        }
        details.bundle = refetched
        let shapes = resolveShapes(from: refetched, cached: [:])
        details.shapes = shapes
        details.shapesFailed = false
    }

    /// Route view (no specific bus) preloads the other directions' stops so the
    /// sheet can page between them.
    private func missingDirections(of bundle: RouteBundle, for selection: RouteSelection) -> [PlainTrip] {
        guard selection.tappedVehicleId == nil else { return [] }
        return bundle.trips.filter { details.directionStops[$0.directionId] == nil }
    }

    private func loadOtherDirections(of bundle: RouteBundle, for selection: RouteSelection) async {
        guard let repository else { return }
        for trip in missingDirections(of: bundle, for: selection) {
            guard let other = await repository.fetchRouteBundle(
                routeId: selection.routeId, tripId: trip.tripId, includeShapes: false
            ), isCurrent(selection) else { continue }
            details.directionStops[trip.directionId] = other.stops
            if trip.directionId == details.direction {
                details.stops = other.stops
            }
        }
    }

    /// Connecting lines per stop (across both directions' stops) — loaded after the
    /// details so a slow or failed lookup never holds up the timeline.
    private func loadStopRoutes(for selection: RouteSelection) async {
        guard let repository else { return }
        let stopIds = Set(details.directionStops.values.flatMap { $0.map(\.stopId) })
        guard !stopIds.isEmpty else { return }
        let connections = await repository.fetchStopRoutes(stopIds: Array(stopIds))
        guard isCurrent(selection) else { return }
        details.stopRoutesFailed = connections == nil
        if let connections {
            details.stopRoutes = connections
        }
    }

    /// Resolves each direction's coordinates from the bundle payload (caching it)
    /// or, when points were skipped, from the route cache. The direction the
    /// screen shows is the active one.
    private func resolveShapes(from bundle: RouteBundle, cached: RouteGeometry) -> [RouteShape] {
        guard let repository else { return [] }
        let geometry = repository.resolveAndCacheGeometry(for: bundle, cached: cached)
        return bundle.shapes.map { shape in
            RouteShape(
                coordinates: geometry[shape.shapeId] ?? [],
                isActive: shape.directionId == details.direction,
                directionId: shape.directionId
            )
        }
    }

    // MARK: - Region

    /// Fraction of the screen the route sheet covers at its current detent —
    /// all centering math frames targets in the visible strip above it.
    private var sheetCoverage: Double {
        guard routeDetent == lowDetent else { return 0.5 }
        return mapSize.height > 0 ? min(peekHeight / mapSize.height, 0.5) : 0.25
    }

    private var mapHeightPerWidth: Double {
        mapSize.width > 0 ? mapSize.height / mapSize.width : 0
    }

    private func center(on coordinate: CLLocationCoordinate2D) {
        moveCamera(to: .centered(
            on: coordinate, span: 0.01, sheetCoverage: sheetCoverage, heightPerWidth: mapHeightPerWidth
        ))
    }

    private func fitRegion(to shape: [CLLocationCoordinate2D]) {
        guard let fitted = MKCoordinateRegion.fitting(
            shape, sheetCoverage: sheetCoverage, heightPerWidth: mapHeightPerWidth
        ) else { return }
        moveCamera(to: fitted)
    }
}
