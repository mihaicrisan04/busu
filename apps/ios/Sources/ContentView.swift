import MapKit
import SwiftUI

struct ContentView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var mapVM = MapViewModel()

    @State private var sheetDetent: PresentationDetent = .fraction(0.15)
    @State private var navigationPath = NavigationPath()

    var body: some View {
        TransitMapView(
            vehicles: repository.vehicles,
            selectedVehicle: mapVM.selectedVehicle,
            routeShape: mapVM.routeShape,
            selectedRoute: mapVM.selectedRoute,
            routeMap: repository.routeMap,
            region: $mapVM.region,
            shouldCenter: $mapVM.shouldCenterOnSelection
        ) { vehicle in
            mapVM.selectVehicle(vehicle)
            sheetDetent = .medium
        }
        .ignoresSafeArea()
        .sheet(isPresented: .constant(true)) {
            NavigationStack(path: $navigationPath) {
                sheetContent
                    .navigationDestination(for: String.self) { destination in
                        if destination == "allRoutes" {
                            RoutesListView()
                        }
                    }
            }
            .presentationDetents([.fraction(0.15), .medium, .large], selection: $sheetDetent)
            .presentationDragIndicator(.hidden)
            .presentationBackgroundInteraction(.enabled(upThrough: .medium))
            .interactiveDismissDisabled()
        }
        .task {
            mapVM.bind(to: repository)
            repository.start()
        }
    }

    @ViewBuilder
    private var sheetContent: some View {
        if let vehicle = mapVM.selectedVehicle {
            RouteSheet(
                vehicle: vehicle,
                route: mapVM.selectedRoute,
                stops: mapVM.routeStops,
                isLoading: mapVM.isLoading,
                isDownloadingShape: mapVM.isDownloadingShape,
                isFavorite: mapVM.selectedRoute.map { favorites.isFavorite(routeId: $0.routeId) } ?? false,
                onToggleFavorite: {
                    guard let route = mapVM.selectedRoute else { return }
                    favorites.toggleFavorite(from: route)
                },
                onClose: {
                    mapVM.clearSelection()
                    sheetDetent = .fraction(0.15)
                }
            )
        } else {
            FavoritesSheet(onShowAllRoutes: { navigationPath.append("allRoutes") }) { favorite in
                let vehicles = repository.vehicles.filter { $0.routeId == favorite.routeId }
                if let vehicle = vehicles.first {
                    mapVM.selectVehicle(vehicle)
                    sheetDetent = .medium
                }
            }
        }
    }
}
