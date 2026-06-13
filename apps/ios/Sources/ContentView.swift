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
        ZStack(alignment: .topTrailing) {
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

            profileButton
                .padding(.trailing, 16)
                .padding(.top, 8)
        }
        .sheet(isPresented: .constant(true)) {
            NavigationStack(path: $navigationPath) {
                sheetContent
                    .navigationDestination(for: String.self) { destination in
                        if destination == "allRoutes" {
                            RoutesListView()
                        }
                    }
            }
            .fontDesign(.rounded)
            .presentationDetents([.height(190), .medium, .large], selection: $sheetDetent)
            .presentationDragIndicator(.visible)
            .presentationBackgroundInteraction(.enabled(upThrough: .medium))
            .interactiveDismissDisabled()
            // presented from the bottom sheet (not the root) so SwiftUI allows
            // it — the trigger is the profile button over the map
            .sheet(isPresented: $showSettings) {
                SettingsView()
            }
        }
        .task {
            mapVM.bind(to: repository)
            repository.start()
        }
    }

    private var profileButton: some View {
        Button { showSettings = true } label: {
            Image(systemName: "person.crop.circle.fill")
                .font(.system(size: 30))
                .symbolRenderingMode(.hierarchical)
                .foregroundStyle(.primary)
                .padding(7)
                .background(.regularMaterial, in: Circle())
                .shadow(color: .black.opacity(0.15), radius: 6, y: 2)
        }
        .accessibilityLabel("Profile and settings")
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
            HomeSheet(onSearch: { navigationPath.append("allRoutes") }) { favorite in
                mapVM.selectFavorite(favorite)
                sheetDetent = .medium
            }
        }
    }
}
