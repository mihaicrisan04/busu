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

    @Published var routes: [LocalRoute] = []
    @Published var routeMap: [Int: LocalRoute] = [:]

    // MARK: - Download State

    @Published var isDownloadingShape = false
    @Published var downloadingShapeId: String?

    // MARK: - Dependencies

    private let convex: ConvexClient
    private let syncManager: SyncManager
    private let downloadProgress = DownloadProgress()
    private var subscriptionTask: Task<Void, Never>?
    private var cancellables = Set<AnyCancellable>()

    init(container: ModelContainer) {
        convex = ConvexService.shared.client
        syncManager = SyncManager(container: container, downloadProgress: downloadProgress)

        downloadProgress.$downloadingShapeId
            .receive(on: DispatchQueue.main)
            .sink { [weak self] shapeId in
                self?.downloadingShapeId = shapeId
                self?.isDownloadingShape = shapeId != nil
            }
            .store(in: &cancellables)
    }

    // MARK: - Lifecycle

    func start() {
        startVehicleSubscription()
        Task {
            await syncManager.syncRoutesIfNeeded()
            await refreshLocalRoutes()
        }
    }

    func stop() {
        subscriptionTask?.cancel()
        subscriptionTask = nil
    }

    // MARK: - Vehicle Subscription

    private func startVehicleSubscription() {
        subscriptionTask = Task {
            for await v in convex.subscribe(to: "queries:vehicles", yielding: [Vehicle].self)
                .replaceError(with: [])
                .values {
                self.vehicles = v
            }
        }
    }

    // MARK: - Routes (Local)

    func refreshLocalRoutes() async {
        let fetched = await syncManager.getAllRoutes()
        routes = fetched
        routeMap = Dictionary(uniqueKeysWithValues: fetched.map { ($0.routeId, $0) })
    }

    func route(for routeId: Int) -> LocalRoute? {
        routeMap[routeId]
    }

    func route(for vehicle: Vehicle) -> LocalRoute? {
        guard let routeId = vehicle.routeId else { return nil }
        return route(for: routeId)
    }

    // MARK: - Shapes (Lazy Load)

    func isShapeCached(_ shapeId: String) async -> Bool {
        await syncManager.isShapeCached(shapeId)
    }

    func getShape(_ shapeId: String) async -> [CLLocationCoordinate2D] {
        await syncManager.getShape(shapeId)
    }

    // MARK: - Convex Actions (Real-Time Fetches)

    func fetchTrips(forRouteId routeId: Int) async -> [PlainTrip] {
        do {
            return try await convex.action(
                "actions:getTripsForRoute",
                with: ["routeId": Int64(routeId)]
            )
        } catch {
            print("❌ Failed to fetch trips: \(error)")
            return []
        }
    }

    func fetchStops(forTripId tripId: String) async -> [PlainStopWithTime] {
        do {
            return try await convex.action(
                "actions:getStopsForTrip",
                with: ["tripId": tripId]
            )
        } catch {
            print("❌ Failed to fetch stops: \(error)")
            return []
        }
    }
}

// MARK: - Plain DTOs for Action Decoding

struct PlainTrip: Decodable, Identifiable {
    let _id: String
    let routeId: Int
    let tripId: String
    let tripHeadsign: String
    let directionId: Int
    let blockId: Int?
    let shapeId: String
    let wheelchairAccessible: Int?
    let bikesAllowed: Int?

    var id: String {
        _id
    }
}

struct PlainStopWithTime: Decodable, Identifiable {
    let _id: String
    let stopId: Int
    let stopName: String
    let stopDesc: String?
    let stopLat: Double
    let stopLon: Double
    let locationType: Int?
    let stopCode: String?
    let arrivalTime: String?
    let sequence: Int

    var id: String {
        _id
    }
}
