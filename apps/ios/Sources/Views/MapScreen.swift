import MapKit
import SwiftUI

/// The map tab: a full-bleed live map and a profile button. Tapping a bus raises
/// the route-detail sheet; the map filters to the selected line while a
/// selection is live. Search lives in the floating tab bar, not on the map.
struct MapScreen: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @EnvironmentObject private var settings: AppSettings
    @ObservedObject var mapVM: MapViewModel

    @Environment(\.scenePhase) private var scenePhase
    @AppStorage("onboarded") private var onboarded = false
    @State private var showSettings = false
    @State private var isOnScreen = false
    @State private var location = LocationService()
    @State private var showLocationDeniedAlert = false
    @State private var selectedStation: PlainStop?
    @State private var stationOrigin: AnalyticsEvent.StopViewOrigin = .mapStation
    /// An arrival tapped in the station sheet — selected once the sheet dismisses,
    /// so the route sheet doesn't fight the station sheet's dismissal.
    @State private var pendingArrival: StopArrival?
    @State private var whatsNew = WhatsNewStore.shared
    /// The route sheet is up and settled. Its pill peek floats where the tab
    /// bar lives, so the bar hides while the sheet is up: after the
    /// presentation, not inside it, or the sheet morphs in from the bar.
    @State private var routeSheetSettled = false
    /// The bottom safe area with the tab bar in place: the map's attribution
    /// keeps sitting on it while the bar is hidden.
    @State private var tabBarInset: CGFloat = 0

    var body: some View {
        ZStack(alignment: .topLeading) {
            TransitMapView(
                vehicles: mapVM.vehicles,
                selectedVehicleId: mapVM.selection?.tappedVehicleId,
                routeShapes: mapVM.routeShapes,
                routeStops: mapVM.routeStops,
                selectionColor: mapVM.selection?.color,
                activeDirectionTripIds: mapVM.activeDirectionTripIds,
                stations: repository.allStops,
                selectedStopId: mapVM.focusedStopId ?? selectedStation?.stopId,
                vehiclePinStyle: settings.vehiclePinStyle,
                tone: BrandTheme.shared.tone,
                clusterEngine: .current,
                attributionInset: tabBarInset,
                region: $mapVM.region,
                shouldCenter: $mapVM.shouldCenterOnSelection,
                onVehicleTap: { mapVM.selectVehicle($0) },
                onStationTap: {
                    stationOrigin = .mapStation
                    selectedStation = $0
                },
                onLocationDenied: { showLocationDeniedAlert = true }
            )
            .ignoresSafeArea()
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { mapVM.mapHeight = $0 }

            // settings shares the controls' top inset (8) so they line up
            VStack(alignment: .leading, spacing: DS.Space.s) {
                settingsButton
                    .sheet(isPresented: $showSettings) {
                        SettingsView()
                    }
                #if DEBUG
                    MapScaleOverlay()
                #endif
            }
            .padding(.leading, 16)
            .padding(.top, 8)
            .sheet(item: $whatsNew.presented, onDismiss: whatsNew.didDismiss) { content in
                WhatsNewSheet(content: content)
            }
        }
        // between the settings button and the compass column
        .overlay(alignment: .top) {
            MapStatusSlot(isMapVisible: isOnScreen && onboarded && !showSettings && scenePhase == .active && whatsNew.presented == nil)
                .padding(.horizontal, 68)
                .padding(.top, 8)
        }
        // presented via isPresented (not item) so selecting another line from a
        // connecting chip swaps the sheet content in place instead of dismissing
        // it (an item-identity change would fire onDismiss → clearSelection).
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: { inset in
            if !routeSheetSettled {
                tabBarInset = inset
            }
        }
        .toolbarVisibility(routeSheetSettled ? .hidden : .automatic, for: .tabBar)
        .sheet(isPresented: routeSheetPresented) {
            routeSheet
                .task {
                    try? await Task.sleep(for: .milliseconds(600))
                    if !Task.isCancelled {
                        withAnimation(.easeInOut(duration: 0.3)) { routeSheetSettled = true }
                    }
                }
        }
        // the bar comes back as the sheet starts to leave, not once it has gone
        .onChange(of: mapVM.selection == nil) { _, cleared in
            if cleared {
                withAnimation(.easeInOut(duration: 0.3)) { routeSheetSettled = false }
            }
        }
        // station tap → its arrivals; tapping an arrival defers bus selection to
        // onDismiss so the route sheet presents cleanly after this one closes
        .sheet(item: $selectedStation, onDismiss: selectPendingArrival) { station in
            StationArrivalsSheet(
                station: station,
                origin: stationOrigin,
                onSelect: { arrival in
                    pendingArrival = arrival
                    selectedStation = nil
                },
                onClose: { selectedStation = nil }
            )
        }
        // a widget's station, once the stops have loaded on a cold launch
        .task(id: "\(mapVM.linkedStopId ?? 0)-\(repository.allStops.count)") { await openLinkedStation() }
        // dragging the sheet to another detent re-frames the focus for the
        // strip of map it leaves visible
        .onChange(of: mapVM.routeDetent) { _, _ in mapVM.detentChanged() }
        // after an update, once the map has sat still with nothing over it
        .task(id: isSettledForWhatsNew) {
            guard isSettledForWhatsNew else { return }
            try? await Task.sleep(for: .seconds(WhatsNewTuning.current.showDelay))
            if !Task.isCancelled {
                whatsNew.presentPending()
            }
        }
        // a reconnect or foreground reruns whatever the open line failed to load
        .task(id: repository.recoveryToken) { mapVM.retryFailedLoads() }
        // onboarding owns the first-run location prompt; the service (and its
        // CLServiceSession) only starts once that flow is done
        .onAppear {
            isOnScreen = true
            if onboarded {
                location.start()
            }
        }
        .onChange(of: onboarded) { _, done in
            if done {
                location.start()
            }
        }
        .onDisappear {
            isOnScreen = false
            location.stop()
        }
        .onChange(of: location.latest) { _, fix in
            autoCenterIfAppropriate(on: fix)
        }
        .alert("Location is off", isPresented: $showLocationDeniedAlert) {
            Button("Open Settings") {
                if let url = URL(string: UIApplication.openSettingsURLString) {
                    UIApplication.shared.open(url)
                }
            }
            Button("Not now", role: .cancel) {}
        } message: {
            Text("Turn on location access for Busu in Settings to see yourself on the map.")
        }
    }

    /// One gentle zoom to the user per launch — only with a fresh fix inside
    /// Cluj, no active selection, and before any follow mode could be running
    /// (`setRegion` would silently cancel tracking).
    private func autoCenterIfAppropriate(on fix: CLLocation?) {
        guard let fix,
              !mapVM.didAutoCenterOnUser,
              mapVM.selection == nil,
              LocationService.isInCluj(fix.coordinate)
        else { return }
        mapVM.didAutoCenterOnUser = true
        mapVM.region = MKCoordinateRegion(
            center: fix.coordinate,
            span: MKCoordinateSpan(latitudeDelta: 0.02, longitudeDelta: 0.02)
        )
        mapVM.shouldCenterOnSelection = true
    }

    /// Move to the bus tapped in a station's arrivals (resolved after the station
    /// sheet has dismissed). Falls back to the line if the vehicle just vanished.
    private func selectPendingArrival() {
        guard let arrival = pendingArrival else { return }
        pendingArrival = nil
        if let vehicle = repository.vehicles.first(where: { $0.id == arrival.vehicleId }) {
            mapVM.selectVehicle(vehicle)
        } else if let route = repository.route(for: arrival.routeId) {
            mapVM.selectLine(route)
        }
    }

    /// Closes whatever sheet is up first: one view can't present two.
    private func openLinkedStation() async {
        guard let stopId = mapVM.linkedStopId,
              let station = repository.allStops.first(where: { $0.stopId == stopId })
        else { return }
        mapVM.linkedStopId = nil
        if mapVM.selection != nil || showSettings {
            mapVM.clearSelection()
            showSettings = false
            try? await Task.sleep(for: .milliseconds(600))
        }
        stationOrigin = .widget
        selectedStation = station
    }

    private var isSettledForWhatsNew: Bool {
        isOnScreen && onboarded && scenePhase == .active && !showSettings && !showLocationDeniedAlert
            && mapVM.selection == nil && selectedStation == nil
            && AppGate.shared.screen == nil && !AppGate.shared.isChecking
    }

    private var routeSheetPresented: Binding<Bool> {
        Binding(
            get: { mapVM.selection != nil },
            set: {
                if !$0 {
                    mapVM.clearSelection()
                }
            }
        )
    }

    private var settingsButton: some View {
        Button { showSettings = true } label: {
            Image(systemName: "gearshape")
                .font(.system(size: 17, weight: .regular))
                .frame(width: 30, height: 30)
        }
        .tint(.primary)
        .controlSize(.small)
        .glassCircleButton()
        .accessibilityLabel("Settings")
    }

    /// Reads live from `mapVM` (not the sheet's captured item) so selecting a bus
    /// of the already-selected line updates the sheet in place.
    @ViewBuilder
    private var routeSheet: some View {
        if let selection = mapVM.selection {
            RouteSheet(
                selection: selection,
                source: .map,
                route: mapVM.selectedRoute,
                bundle: mapVM.bundle,
                vehicle: mapVM.selectedVehicle,
                directionStops: mapVM.directionStops,
                stopRoutes: mapVM.stopRoutes,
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
                onClose: { mapVM.clearSelection() },
                onSelectRoute: { routeId in
                    if let route = repository.route(for: routeId) {
                        mapVM.selectLine(route)
                    }
                },
                onFocusStop: { mapVM.focusStop($0) },
                onSelectArrival: { arrival in
                    if let vehicle = repository.vehicles.first(where: { $0.id == arrival.vehicleId }) {
                        mapVM.selectVehicle(vehicle)
                    } else if let route = repository.route(for: arrival.routeId) {
                        mapVM.selectLine(route)
                    }
                },
                onDirectionChange: { mapVM.selectDirection($0) },
                onPeekHeightChange: { mapVM.peekHeightChanged($0) },
                initialDirection: mapVM.activeDirection
            )
            .id(selection.routeId)
            .fontDesign(.rounded)
            .presentationDetents([mapVM.lowDetent, .medium, .large], selection: $mapVM.routeDetent)
            .presentationDragIndicator(.visible)
            .presentationBackgroundInteraction(.enabled(upThrough: .medium))
            // dismiss only via the sheet's X button (drag still resizes between detents)
            .interactiveDismissDisabled()
        }
    }
}
