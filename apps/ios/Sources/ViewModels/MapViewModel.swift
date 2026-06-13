import Combine
import CoreLocation
import Foundation
import MapKit

@MainActor
final class MapViewModel: ObservableObject {
    @Published var selectedVehicle: Vehicle?
    @Published var selectedRoute: LocalRoute?
    @Published var routeShape: [CLLocationCoordinate2D] = []
    @Published var routeStops: [PlainStopWithTime] = []
    @Published var isLoading = false
    @Published var isDownloadingShape = false
    @Published var shouldCenterOnSelection = false
    @Published var region = MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236),
        span: MKCoordinateSpan(latitudeDelta: 0.05, longitudeDelta: 0.05)
    )

    private weak var repository: TransitDataRepository?
    private var loadTask: Task<Void, Never>?
    private var cancellables = Set<AnyCancellable>()

    func bind(to repository: TransitDataRepository) {
        self.repository = repository
        repository.$isDownloadingShape
            .assign(to: &$isDownloadingShape)
    }

    var vehicles: [Vehicle] {
        repository?.vehicles ?? []
    }

    var routeMap: [Int: LocalRoute] {
        repository?.routeMap ?? [:]
    }

    func selectVehicle(_ vehicle: Vehicle) {
        loadTask?.cancel()

        selectedVehicle = vehicle
        selectedRoute = nil
        routeShape = []
        routeStops = []

        centerOnSelectedVehicle()

        guard let routeId = vehicle.routeId, routeId != 0 else {
            return
        }

        isLoading = true

        loadTask = Task {
            await loadRouteDetails(routeId: routeId, tripId: vehicle.tripId)
            if !Task.isCancelled {
                isLoading = false
            }
        }
    }

    func centerOnSelectedVehicle() {
        guard let vehicle = selectedVehicle,
              let coord = vehicle.coordinate else { return }

        let zoomSpan = 0.01
        let offsetLat = zoomSpan * 0.35

        region = MKCoordinateRegion(
            center: CLLocationCoordinate2D(
                latitude: coord.latitude - offsetLat,
                longitude: coord.longitude
            ),
            span: MKCoordinateSpan(latitudeDelta: zoomSpan, longitudeDelta: zoomSpan)
        )
        shouldCenterOnSelection = true
    }

    private func loadRouteDetails(routeId: Int, tripId: String?) async {
        guard let repository else { return }

        selectedRoute = repository.route(for: routeId)

        let trips = await repository.fetchTrips(forRouteId: routeId)
        guard !Task.isCancelled else { return }

        guard let trip = trips.first(where: { $0.tripId == tripId }) ?? trips.first else {
            return
        }

        async let shapeTask = repository.getShape(trip.shapeId)
        async let stopsTask = repository.fetchStops(forTripId: trip.tripId)

        let (shape, stops) = await (shapeTask, stopsTask)

        guard !Task.isCancelled else { return }
        routeShape = shape
        routeStops = stops
    }

    func clearSelection() {
        loadTask?.cancel()
        selectedVehicle = nil
        selectedRoute = nil
        routeShape = []
        routeStops = []
        isLoading = false
    }
}
