import MapKit
import SwiftUI

/// The map tab: a full-bleed live map and a profile button. Tapping a bus or a
/// station raises the map's sheet, where lines and stations push onto each
/// other; the map shows the buses of whichever is on top. Search lives in the
/// floating tab bar, not on the map.
struct MapScreen: View {
    @Environment(TransitDataRepository.self) private var repository
    let mapVM: MapViewModel
    /// A station a widget or Live Activity asked to open, until its sheet is up.
    @Binding var linkedStation: StationLink.Target?

    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.openStationSearch) private var openStationSearch
    @AppStorage(OnboardingView.completedKey) private var onboarded = false
    @State private var showSettings = false
    /// The map type picker, over the map or over the map's sheet when one is up.
    @State private var showMapType = false
    @State private var isOnScreen = false
    @State private var location = LocationService()
    @State private var showLocationDeniedAlert = false
    @State private var whatsNew = WhatsNewStore.shared
    /// What's New asked for Search's Stations list: it opens once the sheet
    /// that asked (What's New, or Settings around it) has closed.
    @State private var opensStationSearch = false
    /// The map's sheet is up and settled. A line's pill peek floats where the
    /// tab bar lives, so the bar hides while the sheet is up: after the
    /// presentation, not inside it, or the sheet morphs in from the bar.
    @State private var sheetSettled = false
    /// The bottom safe area with the tab bar in place: the map's attribution
    /// keeps sitting on it while the bar is hidden.
    @State private var tabBarInset: CGFloat = 0

    var body: some View {
        let _: Void = RenderProbe.hit("MapScreen")
        ZStack(alignment: .topLeading) {
            LiveMap(
                mapVM: mapVM,
                attributionInset: tabBarInset,
                onLocationDenied: { showLocationDeniedAlert = true },
                onMapTypeTap: { showMapType = true }
            )
            .ignoresSafeArea()
            .onGeometryChange(for: CGSize.self) { $0.size } action: { mapVM.mapSize = $0 }

            // settings shares the controls' top inset (8) so they line up
            VStack(alignment: .leading, spacing: DS.Space.s) {
                settingsButton
                    .sheet(isPresented: $showSettings, onDismiss: settingsClosed) {
                        SettingsView()
                            .environment(\.openStationSearch, stationSearchAfterSheets)
                    }
                #if DEBUG
                    MapScaleOverlay()
                #endif
            }
            .padding(.leading, 16)
            .padding(.top, 8)
            .sheet(item: $whatsNew.presented, onDismiss: openPendingStationSearch) { content in
                WhatsNewSheet(content: content, source: .update)
                    .environment(\.openStationSearch, stationSearchAfterSheets)
            }
        }
        // between the settings button and the control capsule
        .overlay(alignment: .top) {
            MapStatusSlot(isMapVisible: isOnScreen && onboarded && !showSettings && scenePhase == .active && whatsNew.presented == nil)
                .padding(.horizontal, 68)
                .padding(.top, 8)
        }
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: { inset in
            if !sheetSettled {
                tabBarInset = inset
            }
        }
        .toolbarVisibility(sheetSettled ? .hidden : .automatic, for: .tabBar)
        .sheet(isPresented: mapTypeOverMap, onDismiss: openLinkedStation) { MapTypeSheet() }
        .sheet(item: presentedPath) { presented in
            MapSheet(path: presented.path, mapVM: mapVM, showsMapType: $showMapType)
                .task {
                    try? await Task.sleep(for: .milliseconds(600))
                    if !Task.isCancelled {
                        withAnimation(.easeInOut(duration: 0.3)) { sheetSettled = true }
                    }
                }
        }
        // the bar comes back as the sheet starts to leave, not once it has gone
        .onChange(of: mapVM.path.isEmpty) { _, closed in
            if closed {
                withAnimation(.easeInOut(duration: 0.3)) { sheetSettled = false }
            }
        }
        // the picker's presenter swaps with the map's sheet, so it closes instead of jumping between them
        .onChange(of: mapVM.path.isEmpty) { showMapType = false }
        // a widget's station, once the stops hold it: on a cold launch the saved ones, for a new station the refreshed ones
        .task(id: linkedStation?.stopId) {
            guard let linkedStation else { return }
            await repository.refreshStopsIfMissing(linkedStation.stopId)
        }
        .onChange(of: LinkedStation(target: linkedStation, isKnown: isLinkedStationKnown), initial: true) {
            openLinkedStation()
        }
        #if DEBUG
        .onChange(of: scenePhase) { _, phase in
            if phase != .active {
                MapPerformance.shared.finish("App inactive")
            }
        }
        #endif
        // Re-frame the map for the strip left visible above the sheet.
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
              mapVM.path.isEmpty,
              LocationService.isInCluj(fix.coordinate)
        else { return }
        mapVM.didAutoCenterOnUser = true
        mapVM.moveCamera(to: MKCoordinateRegion(
            center: fix.coordinate,
            span: MKCoordinateSpan(latitudeDelta: 0.02, longitudeDelta: 0.02)
        ))
    }

    private var isLinkedStationKnown: Bool {
        linkedStation.map { repository.stopsById[$0.stopId] != nil } ?? false
    }

    /// Settings or the map type picker closes first, and this runs again once it has: one view can't
    /// present two sheets.
    private func openLinkedStation() {
        guard let target = linkedStation,
              let station = repository.stopsById[target.stopId]
        else { return }
        guard !showSettings, !mapTypeOverMap.wrappedValue else {
            showSettings = false
            showMapType = false
            return
        }
        linkedStation = nil
        mapVM.openStation(station, from: AnalyticsEvent.StopViewOrigin(target.opener))
    }

    private func settingsClosed() {
        openLinkedStation()
        openPendingStationSearch()
    }

    /// Closes What's New and Settings, then opens Search on Stations.
    private var stationSearchAfterSheets: OpenStationSearchAction? {
        guard openStationSearch != nil else { return nil }
        return OpenStationSearchAction {
            opensStationSearch = true
            whatsNew.presented = nil
            showSettings = false
        }
    }

    private func openPendingStationSearch() {
        guard opensStationSearch else { return }
        opensStationSearch = false
        openStationSearch?()
    }

    private var isSettledForWhatsNew: Bool {
        isOnScreen && onboarded && scenePhase == .active && !showSettings && !showMapType && !showLocationDeniedAlert
            && mapVM.path.isEmpty
            && AppGate.shared.screen == nil && !AppGate.shared.isChecking
    }

    /// The map's sheet presents the picker itself while it's up: one view can't
    /// present two sheets.
    private var mapTypeOverMap: Binding<Bool> {
        Binding(
            get: { showMapType && mapVM.path.isEmpty },
            set: { showMapType = $0 }
        )
    }

    /// The sheet's identity never changes, so a new path updates it in place;
    /// it keeps the last one it was given while it closes.
    private var presentedPath: Binding<PresentedPath?> {
        Binding(
            get: { mapVM.path.isEmpty ? nil : PresentedPath(path: mapVM.path) },
            set: {
                if $0 == nil {
                    mapVM.close()
                }
            }
        )
    }

    private var settingsButton: some View {
        Button { showSettings = true } label: {
            Image(systemName: "gearshape")
                .font(.system(size: 17, weight: .regular))
                .frame(width: 34, height: 34)
        }
        .tint(.primary)
        .controlSize(.small)
        .glassCircleButton()
        .accessibilityLabel("Settings")
    }
}

/// The map itself, apart from the screen around it: the bus feed, the open
/// line's shape and the camera redraw this alone, never the sheets and
/// controls beside it.
private struct LiveMap: View {
    let mapVM: MapViewModel
    let attributionInset: CGFloat
    let onLocationDenied: () -> Void
    let onMapTypeTap: () -> Void

    @Environment(TransitDataRepository.self) private var repository
    @Environment(\.busStopEtasSource) private var busStopEtasSource
    @EnvironmentObject private var settings: AppSettings

    var body: some View {
        TransitMapView(
            vehicles: mapVM.vehicles,
            selectedVehicleId: mapVM.selection?.tappedVehicleId,
            routeLineId: mapVM.selection?.routeId,
            routeShapes: mapVM.shownShapes,
            stationRoutes: mapVM.shownStationRoutes,
            routeStops: mapVM.shownStops,
            routeStopMinutes: mapVM.routeStopMinutes,
            selectionColor: mapVM.selection?.color,
            activeDirectionTripIds: mapVM.activeDirectionTripIds,
            stations: repository.allStops,
            selectedStopId: mapVM.selectedStopId,
            vehiclePinStyle: settings.vehiclePinStyle,
            mapType: settings.mapType,
            tone: BrandTheme.shared.tone,
            clusterEngine: .current,
            attributionInset: attributionInset,
            initialRegion: mapVM.region,
            cameraMove: mapVM.cameraMove,
            onRegionSettled: { mapVM.region = $0 },
            onVehicleTap: { mapVM.selectVehicle($0) },
            onStationTap: { mapVM.selectStation($0) },
            onRouteStopOpen: { mapVM.pushStation(PlainStop($0), from: .mapLineStop) },
            onLocationDenied: onLocationDenied,
            onMapTypeTap: onMapTypeTap
        )
        #if DEBUG
        .onChange(of: MapProbe.options.live, initial: true) { _, live in
            repository.freezeMapFleet(!live)
        }
        #endif
        .task(id: MapProbe.options.live ? mapVM.followedVehicleId : nil) {
            await mapVM.followTappedBus(busStopEtasSource)
        }
    }
}

private struct PresentedPath: Identifiable {
    let path: [MapDestination]

    var id: Int {
        0
    }
}

/// When a linked station can open: it's set, and the stops loaded so far hold it.
private struct LinkedStation: Equatable {
    let target: StationLink.Target?
    let isKnown: Bool
}
