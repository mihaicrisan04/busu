import MapKit
import SwiftUI

struct ContentView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var mapVM = MapViewModel()

    @State private var sheetDetent: PresentationDetent = .height(190)
    @State private var navigationPath = NavigationPath()
    @State private var showSettings = false

    var body: some View {
        TransitMapView(
            vehicles: mapVM.vehicles,
            selectedVehicleId: mapVM.selection?.tappedVehicleId,
            routeShapes: mapVM.routeShapes,
            routeStops: mapVM.routeStops,
            selectionColor: mapVM.selection?.color,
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
            .presentationDetents([.height(190), .medium, .large], selection: $sheetDetent)
            .presentationDragIndicator(.hidden)
            .presentationBackgroundInteraction(.enabled(upThrough: .medium))
            .interactiveDismissDisabled()
            .sheet(isPresented: $showSettings) {
                SettingsView()
            }
        }
        .task {
            mapVM.bind(to: repository)
            repository.start()
        }
    }

    @ViewBuilder
    private var sheetContent: some View {
        if let selection = mapVM.selection {
            RouteSheet(
                selection: selection,
                route: mapVM.selectedLocalRoute,
                bundle: mapVM.bundle,
                vehicle: mapVM.selectedVehicle,
                stops: mapVM.routeStops,
                schedule: mapVM.schedule,
                liveCount: mapVM.vehicles.count,
                isLoading: mapVM.isLoadingDetails,
                isFavorite: favorites.isFavorite(routeId: selection.routeId),
                onToggleFavorite: {
                    favorites.toggleFavorite(
                        routeId: selection.routeId,
                        shortName: selection.shortName,
                        routeColor: selection.routeColorHex,
                        routeType: selection.routeType,
                        shapeId: mapVM.bundle?.activeTrip?.shapeId
                    )
                },
                onClose: {
                    mapVM.clearSelection()
                    sheetDetent = .height(190)
                }
            )
            .id(selection.routeId)
        } else {
            HomeSheet(
                onSearch: { navigationPath.append("allRoutes") },
                onOpenSettings: { showSettings = true }
            ) { favorite in
                mapVM.selectFavorite(favorite)
                sheetDetent = .medium
            }
        }
    }
}
