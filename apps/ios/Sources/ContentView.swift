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
        if let selection = mapVM.selection {
            RouteSheet(
                selection: selection,
                route: mapVM.selectedLocalRoute,
                bundle: mapVM.bundle,
                vehicle: mapVM.selectedVehicle,
                stops: mapVM.routeStops,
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
                    sheetDetent = .fraction(0.15)
                }
            )
        } else {
            FavoritesSheet(onShowAllRoutes: { navigationPath.append("allRoutes") }) { favorite in
                mapVM.selectFavorite(favorite)
                sheetDetent = .medium
            }
        }
    }
}
