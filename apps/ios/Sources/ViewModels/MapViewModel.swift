import Combine
import CoreLocation
import Foundation
import MapKit
import SwiftUI

/// Selecting anything on the map selects a route. Carries enough identity
/// (from the enriched vehicle or the stored favorite) to render the sheet
/// header instantly, before the bundle arrives.
struct RouteSelection: Equatable, Identifiable {
    let routeId: Int
    let shortName: String
    let routeColorHex: String?
    let routeType: Int
    let tappedVehicleId: String?
    let tripId: String?

    /// identity is the route — selecting a different vehicle of the same line
    /// updates content in place rather than re-presenting the sheet.
    var id: Int {
        routeId
    }

    init(vehicle: Vehicle) {
        routeId = vehicle.routeId
        shortName = vehicle.routeShortName
        routeColorHex = vehicle.routeColor
        routeType = vehicle.routeType
        tappedVehicleId = vehicle.id
        tripId = vehicle.tripId
    }

    init(favorite: FavoriteRoute) {
        routeId = favorite.routeId
        shortName = favorite.shortName
        routeColorHex = favorite.routeColor
        routeType = favorite.routeType
        tappedVehicleId = nil
        tripId = nil
    }

    init(route: Route) {
        routeId = route.routeId
        shortName = route.shortName
        routeColorHex = route.routeColor
        routeType = route.routeType
        tappedVehicleId = nil
        tripId = nil
    }

    var color: Color {
        Color.forLine(routeType: routeType, shortName: shortName)
    }

    var typeLabel: String {
        switch routeType {
        case 0: return String(localized: "Tram")
        case 3: return String(localized: "Bus")
        case 11: return String(localized: "Trolleybus")
        default: return String(localized: "Bus")
        }
    }
}

/// One direction's drawable polyline. `isActive` is the direction currently shown
/// in the sheet (full opacity); the other is dimmed underneath.
struct RouteShape {
    let coordinates: [CLLocationCoordinate2D]
    let isActive: Bool
    let directionId: Int
}

@MainActor
final class MapViewModel: ObservableObject {
    @Published var selection: RouteSelection?
    /// A station a widget or Live Activity asked to open, until its sheet is up.
    @Published var linkedStopId: Int?
    @Published var bundle: RouteBundle?
    @Published var routeShapes: [RouteShape] = []
    @Published var routeStops: [PlainStopWithTime] = []
    @Published var directionStops: [Int: [PlainStopWithTime]] = [:]
    @Published var stopRoutes: [Int: [ConnectingRoute]] = [:]
    @Published var schedule: [PlainSchedule] = []
    /// The stop being viewed in the sheet — its map pin shows the active state.
    @Published var focusedStopId: Int?
    @Published var isLoadingDetails = false
    @Published var shouldCenterOnSelection = false
    @Published var region = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236),
        span: MKCoordinateSpan(latitudeDelta: 0.05, longitudeDelta: 0.05)
    )

    /// Height of the route sheet's peek: its header plus the ticket tiles when
    /// they're on, as the sheet measured them. 220 until the first measurement.
    @Published private(set) var peekHeight: CGFloat = 220

    /// The route sheet's smallest detent — leaves the fitted polyline visible.
    var lowDetent: PresentationDetent {
        .height(peekHeight)
    }

    /// Full height of the map, for the share of it the peeking sheet covers.
    var mapHeight: CGFloat = 0

    /// Detent of the map's route sheet. Owned here so "view on map" can start
    /// the sheet low instead of half-covering the route it just framed.
    @Published var routeDetent: PresentationDetent = .medium

    /// One gentle auto-center on the user per launch (gated on a Cluj fix).
    var didAutoCenterOnUser = false

    private weak var repository: TransitDataRepository?
    private var loadTask: Task<Void, Never>?
    private var retryTask: Task<Void, Never>?
    /// Set by `selectLine` — fit the region to the full route shape when it
    /// loads, even if the line has live vehicles.
    private var fitToShapeOnLoad = false
    /// Parts of the selected line that failed to load — recovery reruns just those.
    private(set) var stopRoutesFailed = false
    private(set) var scheduleFailed = false
    private(set) var shapesFailed = false
    /// The stop the sheet is viewing — kept whole (not just the id) so a detent
    /// change can re-centre on it without a lookup.
    private var focusedStop: PlainStopWithTime?

    func bind(to repository: TransitDataRepository) {
        self.repository = repository
    }

    /// Map shows only the selected route's vehicles while a selection is active.
    var vehicles: [Vehicle] {
        guard !StateOverride.current.hidesVehicles else { return [] }
        let all = repository?.vehicles ?? []
        guard let selection else { return all }
        return all.filter { $0.routeId == selection.routeId }
    }

    /// Trip ids running the direction the sheet is showing — the map grays out
    /// every other bus on the line. Empty (nothing grayed) until the bundle
    /// arrives or when nothing is selected.
    var activeDirectionTripIds: Set<String> {
        guard selection != nil, let bundle else { return [] }
        let dir = routeShapes.first(where: \.isActive)?.directionId
            ?? bundle.activeTrip?.directionId
        guard let dir else { return [] }
        return Set(bundle.trips.filter { $0.directionId == dir }.map(\.tripId))
    }

    /// Live row for the tapped vehicle — keeps speed fresh, disappears
    /// gracefully if the vehicle goes out of service mid-selection.
    var selectedVehicle: Vehicle? {
        guard let id = selection?.tappedVehicleId else { return nil }
        return repository?.vehicles.first { $0.id == id }
    }

    var selectedRoute: Route? {
        guard let selection else { return nil }
        return repository?.route(for: selection.routeId)
    }

    func selectVehicle(_ vehicle: Vehicle) {
        select(RouteSelection(vehicle: vehicle))
        center(on: vehicle.coordinate)
    }

    func selectFavorite(_ favorite: FavoriteRoute) {
        let liveVehicle = repository?.vehicles.first { $0.routeId == favorite.routeId }
        select(RouteSelection(favorite: favorite))
        if let liveVehicle {
            center(on: liveVehicle.coordinate)
        }
        // with no live vehicle the map fits to the shape once it loads
    }

    /// "View on map" from a line detail: select the line with no bus chosen and
    /// fit the map to its whole polyline once the shape loads — never zoomed in
    /// on one vehicle or end of the route.
    func selectLine(_ route: Route) {
        select(RouteSelection(route: route))
        fitToShapeOnLoad = true
    }

    /// The bus's direction (live bus) or direction 0 (route view) — where the
    /// sheet's direction pager opens.
    var activeDirection: Int {
        bundle?.activeTrip?.directionId ?? 0
    }

    /// The sheet's stop view opened (centre + activate its pin) or closed (nil —
    /// clear the pin and restore the pre-stop view: the tapped bus if there is
    /// one, otherwise the whole route).
    func focusStop(_ stop: PlainStopWithTime?) {
        focusedStopId = stop?.stopId
        focusedStop = stop
        reframeCurrentFocus()
    }

    /// The sheet moved to another detent — the visible map strip changed size,
    /// so re-frame whatever is in focus for it.
    /// The sheet re-measured its peek. A sheet resting there moves with it, so
    /// the detent selection never points at a detent that's no longer offered.
    func peekHeightChanged(_ height: CGFloat) {
        guard abs(height - peekHeight) >= 1 else { return }
        let wasPeeking = routeDetent == lowDetent
        peekHeight = height
        if wasPeeking {
            routeDetent = lowDetent
        }
    }

    func detentChanged() {
        guard selection != nil else { return }
        reframeCurrentFocus()
    }

    /// Centre/fit the current focus for the visible strip: the viewed stop,
    /// else the tapped bus, else the whole route.
    private func reframeCurrentFocus() {
        if let stop = focusedStop {
            center(on: CLLocationCoordinate2D(latitude: stop.stopLat, longitude: stop.stopLon))
        } else if let vehicle = selectedVehicle {
            center(on: vehicle.coordinate)
        } else {
            let active = (routeShapes.first(where: \.isActive) ?? routeShapes.first)?.coordinates ?? []
            if !active.isEmpty {
                fitRegion(to: active)
            }
        }
    }

    /// The sheet toggled direction — highlight that direction's polyline + draw its
    /// stops on the map (both are already loaded, so no fetch).
    func selectDirection(_ dir: Int) {
        routeShapes = routeShapes.map {
            RouteShape(coordinates: $0.coordinates, isActive: $0.directionId == dir, directionId: $0.directionId)
        }
        if let stops = directionStops[dir] {
            routeStops = stops
        }
    }

    func clearSelection() {
        loadTask?.cancel()
        retryTask?.cancel()
        retryTask = nil
        selection = nil
        bundle = nil
        routeShapes = []
        routeStops = []
        directionStops = [:]
        stopRoutes = [:]
        schedule = []
        focusedStopId = nil
        focusedStop = nil
        isLoadingDetails = false
        stopRoutesFailed = false
        scheduleFailed = false
        shapesFailed = false
    }

    /// Recovery: rerun the selected line's loads that failed, in place, keeping
    /// whatever already loaded on screen.
    func retryFailedLoads() {
        guard let selection, !isLoadingDetails, retryTask == nil else { return }
        guard let bundle else {
            let fitToShape = fitToShapeOnLoad
            select(selection)
            fitToShapeOnLoad = fitToShape
            return
        }
        let retrySchedule = scheduleFailed
        let retryShapes = shapesFailed
        let retryDirections = !missingDirections(of: bundle, for: selection).isEmpty
        let retryConnections = stopRoutesFailed || retryDirections
        guard retrySchedule || retryShapes || retryConnections else { return }
        retryTask = Task {
            if retrySchedule {
                await loadSchedule(for: selection)
            }
            if retryShapes {
                await loadShapePoints(for: selection)
            }
            if retryDirections {
                await loadOtherDirections(of: bundle, for: selection)
            }
            if retryConnections {
                await loadStopRoutes(for: selection)
            }
            // a cancelled retry was already replaced by a new selection
            if !Task.isCancelled {
                retryTask = nil
            }
        }
    }

    // MARK: - Details Loading

    private func select(_ newSelection: RouteSelection) {
        loadTask?.cancel()
        retryTask?.cancel()
        retryTask = nil
        fitToShapeOnLoad = false
        // each newly opened line/bus starts at medium ("view on map" lowers it
        // after); re-selecting the same line keeps the user's detent
        if selection?.id != newSelection.id {
            routeDetent = .medium
        }
        selection = newSelection
        bundle = nil
        routeShapes = []
        routeStops = []
        directionStops = [:]
        stopRoutes = [:]
        schedule = []
        focusedStopId = nil
        focusedStop = nil
        isLoadingDetails = true
        stopRoutesFailed = false
        scheduleFailed = false
        shapesFailed = false

        loadTask = Task {
            async let scheduleLoad: Void = loadSchedule(for: newSelection)
            await loadDetails(for: newSelection)
            await scheduleLoad
            if isCurrent(newSelection) {
                isLoadingDetails = false
            }
            await loadStopRoutes(for: newSelection)
        }
    }

    /// A load's result still belongs on screen: not cancelled, same selection.
    private func isCurrent(_ selection: RouteSelection) -> Bool {
        !Task.isCancelled && self.selection == selection
    }

    /// Loads the line's timetable alongside the bundle (independent of it, so it
    /// still loads if the bundle fails): the cached one first, then the current
    /// one. A failed fetch keeps the cached rows on screen and stays retryable.
    private func loadSchedule(for selection: RouteSelection) async {
        guard let repository else { return }
        if schedule.isEmpty {
            let cached = await repository.cachedRouteSchedule(routeShortName: selection.shortName)
            guard isCurrent(selection) else { return }
            schedule = cached
        }
        let rows = await repository.fetchRouteSchedule(routeShortName: selection.shortName)
        guard isCurrent(selection) else { return }
        if let rows {
            schedule = rows
        }
        scheduleFailed = rows == nil
    }

    private func loadDetails(for selection: RouteSelection) async {
        guard let repository else { return }

        let tripId = selection.tripId

        // shapeId convention is "{routeId}_{direction}" — a probe to skip the
        // heavy points payload only when BOTH directions are cached and fresh
        // (30-day TTL). Confirmed against the bundle's real shapeIds below.
        let includePoints = await !repository.areShapesFresh([
            "\(selection.routeId)_0", "\(selection.routeId)_1"
        ])

        guard let bundle = await repository.fetchRouteBundle(
            routeId: selection.routeId,
            tripId: tripId,
            includeShapes: includePoints
        ), isCurrent(selection) else { return }

        self.bundle = bundle
        routeStops = bundle.stops
        if let activeDir = bundle.activeTrip?.directionId {
            directionStops[activeDir] = bundle.stops
        }

        let shapes = await resolveShapes(from: bundle)
        guard isCurrent(selection) else { return }
        routeShapes = shapes

        // Cache probe guessed wrong shapeIds: points were skipped but aren't in
        // the cache. Refetch once with points and re-resolve.
        if !includePoints, shapes.contains(where: { $0.coordinates.isEmpty }) {
            await loadShapePoints(for: selection)
            guard isCurrent(selection) else { return }
        }

        if fitToShapeOnLoad || (selection.tappedVehicleId == nil && vehicles.isEmpty) {
            let active = (routeShapes.first(where: \.isActive) ?? routeShapes.first)?.coordinates ?? []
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
                shapesFailed = true
            }
            return
        }
        bundle = refetched
        var shapes = await resolveShapes(from: refetched)
        guard isCurrent(selection) else { return }
        if let shown = routeShapes.first(where: \.isActive)?.directionId {
            shapes = shapes.map { RouteShape(coordinates: $0.coordinates, isActive: $0.directionId == shown, directionId: $0.directionId) }
        }
        routeShapes = shapes
        shapesFailed = false
    }

    /// Route view (no specific bus) preloads the other directions' stops so the
    /// sheet can page between them.
    private func missingDirections(of bundle: RouteBundle, for selection: RouteSelection) -> [PlainTrip] {
        guard selection.tappedVehicleId == nil else { return [] }
        return bundle.trips.filter { directionStops[$0.directionId] == nil }
    }

    private func loadOtherDirections(of bundle: RouteBundle, for selection: RouteSelection) async {
        guard let repository else { return }
        for trip in missingDirections(of: bundle, for: selection) {
            guard let other = await repository.fetchRouteBundle(
                routeId: selection.routeId, tripId: trip.tripId, includeShapes: false
            ), isCurrent(selection) else { continue }
            directionStops[trip.directionId] = other.stops
        }
    }

    /// Connecting lines per stop (across both directions' stops) — loaded after the
    /// details so a slow or failed lookup never holds up the timeline.
    private func loadStopRoutes(for selection: RouteSelection) async {
        guard let repository else { return }
        let stopIds = Set(directionStops.values.flatMap { $0.map(\.stopId) })
        guard !stopIds.isEmpty else { return }
        let connections = await repository.fetchStopRoutes(stopIds: Array(stopIds))
        guard isCurrent(selection) else { return }
        stopRoutesFailed = connections == nil
        if let connections {
            stopRoutes = connections
        }
    }

    /// Resolves each direction's coordinates from the bundle payload (caching it)
    /// or, when points were skipped, from the SwiftData cache.
    private func resolveShapes(from bundle: RouteBundle) async -> [RouteShape] {
        guard let repository else { return [] }
        let activeTripId = bundle.activeTrip?.tripId

        var shapes: [RouteShape] = []
        for shape in bundle.shapes {
            let coordinates = shape.points.isEmpty
                ? await repository.getCachedShape(shape.shapeId)
                : await repository.cacheShape(shape.shapeId, points: shape.points)
            shapes.append(RouteShape(
                coordinates: coordinates,
                isActive: shape.tripId == activeTripId,
                directionId: shape.directionId
            ))
        }
        return shapes
    }

    // MARK: - Region

    /// Fraction of the screen the route sheet covers at its current detent —
    /// all centering math frames targets in the visible strip above it.
    private var sheetCoverage: Double {
        guard routeDetent == lowDetent else { return 0.5 }
        return mapHeight > 0 ? min(peekHeight / mapHeight, 0.5) : 0.25
    }

    private func center(on coordinate: CLLocationCoordinate2D) {
        let zoomSpan = 0.01
        // shift the map centre south so the target sits in the middle of the
        // strip the sheet leaves visible
        let offsetLat = zoomSpan * sheetCoverage / 2

        region = MKCoordinateRegion(
            center: CLLocationCoordinate2D(
                latitude: coordinate.latitude - offsetLat,
                longitude: coordinate.longitude
            ),
            span: MKCoordinateSpan(latitudeDelta: zoomSpan, longitudeDelta: zoomSpan)
        )
        shouldCenterOnSelection = true
    }

    private func fitRegion(to shape: [CLLocationCoordinate2D]) {
        guard let minLat = shape.map(\.latitude).min(),
              let maxLat = shape.map(\.latitude).max(),
              let minLon = shape.map(\.longitude).min(),
              let maxLon = shape.map(\.longitude).max() else { return }

        // widen the span so the whole shape fits in the strip above the sheet,
        // and shift the centre south so the shape occupies that strip
        let coverage = sheetCoverage
        let latDelta = ((maxLat - minLat) * 1.3 + 0.005) / (1 - coverage)
        region = MKCoordinateRegion(
            center: CLLocationCoordinate2D(
                latitude: (minLat + maxLat) / 2 - latDelta * coverage / 2,
                longitude: (minLon + maxLon) / 2
            ),
            span: MKCoordinateSpan(
                latitudeDelta: latDelta,
                longitudeDelta: (maxLon - minLon) * 1.3 + 0.005
            )
        )
        shouldCenterOnSelection = true
    }
}
