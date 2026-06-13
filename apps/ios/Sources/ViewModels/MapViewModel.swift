import Combine
import CoreLocation
import Foundation
import MapKit
import SwiftUI

/// Selecting anything on the map selects a route. Carries enough identity
/// (from the enriched vehicle or the stored favorite) to render the sheet
/// header instantly, before the bundle arrives.
struct RouteSelection: Equatable {
    let routeId: Int
    let shortName: String
    let routeColorHex: String?
    let routeType: Int
    let tappedVehicleId: String?
    let tripId: String?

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

    var color: Color {
        guard let hex = routeColorHex else { return .blue }
        return Color(hex: hex)
    }

    var typeLabel: String {
        switch routeType {
        case 0: return "Tram"
        case 3: return "Bus"
        case 11: return "Trolleybus"
        default: return "Bus"
        }
    }
}

@MainActor
final class MapViewModel: ObservableObject {
    @Published var selection: RouteSelection?
    @Published var bundle: RouteBundle?
    @Published var routeShape: [CLLocationCoordinate2D] = []
    @Published var routeStops: [PlainStopWithTime] = []
    @Published var isLoadingDetails = false
    @Published var shouldCenterOnSelection = false
    @Published var region = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236),
        span: MKCoordinateSpan(latitudeDelta: 0.05, longitudeDelta: 0.05)
    )

    private weak var repository: TransitDataRepository?
    private var loadTask: Task<Void, Never>?

    func bind(to repository: TransitDataRepository) {
        self.repository = repository
    }

    /// Map shows only the selected route's vehicles while a selection is active.
    var vehicles: [Vehicle] {
        let all = repository?.vehicles ?? []
        guard let selection else { return all }
        return all.filter { $0.routeId == selection.routeId }
    }

    /// Live row for the tapped vehicle — keeps speed fresh, disappears
    /// gracefully if the vehicle goes out of service mid-selection.
    var selectedVehicle: Vehicle? {
        guard let id = selection?.tappedVehicleId else { return nil }
        return repository?.vehicles.first { $0.id == id }
    }

    var selectedLocalRoute: LocalRoute? {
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

    func clearSelection() {
        loadTask?.cancel()
        selection = nil
        bundle = nil
        routeShape = []
        routeStops = []
        isLoadingDetails = false
    }

    // MARK: - Details Loading

    private func select(_ newSelection: RouteSelection) {
        loadTask?.cancel()
        selection = newSelection
        bundle = nil
        routeShape = []
        routeStops = []
        isLoadingDetails = true

        loadTask = Task {
            await loadDetails(for: newSelection)
            if !Task.isCancelled {
                isLoadingDetails = false
            }
        }
    }

    private func loadDetails(for selection: RouteSelection) async {
        guard let repository else { return }

        // shapeId convention is "{routeId}_{direction}" — used only as a cache
        // probe to skip the heavy shape payload; verified against the bundle below
        let candidateShapeId = selection.tripId ?? "\(selection.routeId)_0"
        let probablyCached = await repository.isShapeCached(candidateShapeId)

        guard let bundle = await repository.fetchRouteBundle(
            routeId: selection.routeId,
            tripId: selection.tripId,
            includeShape: !probablyCached
        ), !Task.isCancelled else { return }

        self.bundle = bundle
        routeStops = bundle.stops

        guard let trip = bundle.activeTrip else { return }

        var shape: [CLLocationCoordinate2D] = []
        if let points = bundle.shape {
            shape = await repository.cacheShape(trip.shapeId, points: points)
        } else if await repository.isShapeCached(trip.shapeId) {
            shape = await repository.getCachedShape(trip.shapeId)
        } else if let refetched = await repository.fetchRouteBundle(
            routeId: selection.routeId,
            tripId: trip.tripId,
            includeShape: true
        ), let points = refetched.shape {
            // cache probe guessed the wrong shapeId — fetch the shape after all
            shape = await repository.cacheShape(trip.shapeId, points: points)
        }

        guard !Task.isCancelled else { return }
        routeShape = shape

        if selection.tappedVehicleId == nil, vehicles.isEmpty, !shape.isEmpty {
            fitRegion(to: shape)
        }
    }

    // MARK: - Region

    private func center(on coordinate: CLLocationCoordinate2D) {
        let zoomSpan = 0.01
        let offsetLat = zoomSpan * 0.35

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

        region = MKCoordinateRegion(
            center: CLLocationCoordinate2D(
                latitude: (minLat + maxLat) / 2,
                longitude: (minLon + maxLon) / 2
            ),
            span: MKCoordinateSpan(
                latitudeDelta: (maxLat - minLat) * 1.3 + 0.005,
                longitudeDelta: (maxLon - minLon) * 1.3 + 0.005
            )
        )
        shouldCenterOnSelection = true
    }
}
