import SwiftUI

/// The map's one sheet: a navigation stack of stations and lines. A bus in a
/// station pushes its line, a stop on a line pushes its station, back pops and
/// the X closes them all. `MapViewModel.path` is the stack; each screen keeps
/// its own pinned header in place of the navigation bar.
struct MapSheet: View {
    /// The path the sheet was last given: it keeps drawing it while it closes.
    let path: [MapDestination]
    @Bindable var mapVM: MapViewModel
    /// The map type picker, presented over this sheet while it's up.
    @Binding var showsMapType: Bool

    var body: some View {
        let _: Void = RenderProbe.hit("MapSheet")
        NavigationStack(path: pushed) {
            Group {
                if let root = path.first {
                    screen(root, onBack: nil)
                        .id(root.screenID)
                }
            }
            .background(BackSwipe())
            .navigationDestination(for: MapDestination.self) { destination in
                screen(destination) { mapVM.pop() }
            }
        }
        #if DEBUG
        .onAppear { MapProbe.mark("Sheet mounted") }
        .onDisappear { MapProbe.mark("Sheet disappeared") }
        #endif
        .fontDesign(.rounded)
        .presentationDetents(detents, selection: $mapVM.routeDetent)
        .presentationDragIndicator(.visible)
        .presentationBackgroundInteraction(.enabled(upThrough: .medium))
        // closes only by its X: a drag moves it between detents
        .interactiveDismissDisabled()
        .sheet(isPresented: $showsMapType) { MapTypeSheet() }
    }

    private var pushed: Binding<[MapDestination]> {
        Binding(
            get: { Array(path.dropFirst()) },
            set: { mapVM.setPushed($0) }
        )
    }

    private var detents: Set<PresentationDetent> {
        [mapVM.lowDetent, .medium, .large]
    }

    private func screen(_ destination: MapDestination, onBack: (() -> Void)?) -> some View {
        Group {
            #if DEBUG
                if !MapPerformance.shared.options.sheet {
                    HeaderCloseButton(action: mapVM.close)
                } else {
                    content(destination, onBack: onBack)
                }
            #else
                content(destination, onBack: onBack)
            #endif
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    @ViewBuilder
    private func content(_ destination: MapDestination, onBack: (() -> Void)?) -> some View {
        switch destination {
        case let .station(station):
            StationArrivalsSheet(
                station: station,
                onSelect: { mapVM.selectArrival($0) },
                onBack: onBack,
                onClose: { mapVM.close() },
                onVehicles: { mapVM.stationVehiclesChanged($0, at: station.stopId) },
                onLines: { mapVM.stationLinesChanged($0, at: station.stopId) }
            )
        case let .line(line):
            LineScreen(line: line, mapVM: mapVM, onBack: onBack)
        }
    }
}

/// A line in the map's sheet: `RouteSheet` over the details the map loaded for it.
private struct LineScreen: View {
    let line: RouteSelection
    let mapVM: MapViewModel
    let onBack: (() -> Void)?

    @Environment(TransitDataRepository.self) private var repository
    @EnvironmentObject private var favorites: FavoritesManager
    @EnvironmentObject private var settings: AppSettings

    var body: some View {
        let _: Void = RenderProbe.hit("LineScreen")
        let details = mapVM.details(for: line)
        RouteSheet(
            content: RouteSheet.Content(
                selection: line,
                route: repository.route(for: line.routeId),
                bundle: details.bundle,
                liveVehicleId: line.tappedVehicleId.flatMap { repository.isLiveOnMap($0) ? $0 : nil },
                directionStops: details.directionStops,
                stopRoutes: details.stopRoutes,
                schedule: details.schedule,
                isLoading: details.isLoading,
                isFavorite: favorites.isFavorite(routeId: line.routeId),
                showsTickets: settings.showsBuyTickets,
                initialDirection: details.direction ?? 0
            ),
            actions: RouteSheet.Actions(
                onToggleFavorite: {
                    favorites.toggleFavorite(routeId: line.routeId, shortName: line.shortName, routeType: line.routeType)
                },
                onBack: onBack,
                onClose: { mapVM.close() },
                onSelectRoute: { routeId in
                    if let route = repository.route(for: routeId) {
                        mapVM.pushLine(route)
                    }
                },
                onSelectStop: { mapVM.pushStation(PlainStop($0), from: .line) },
                onDirectionChange: { mapVM.selectDirection($0) },
                onPeekHeightChange: { mapVM.linePeekHeightChanged($0) },
                busStopMinutes: { mapVM.stopMinutes(of: line.tappedVehicleId) }
            )
        )
        .equatable()
    }
}

/// UIKit turns its back swipes off along with the navigation bar; the screens
/// here hide the bar for their own headers, so this answers for the swipes
/// instead. Without the system's say on what else is under the finger, the
/// swipe starts from the leading edge only.
private struct BackSwipe: UIViewControllerRepresentable {
    func makeUIViewController(context _: Context) -> Controller {
        Controller()
    }

    func updateUIViewController(_: Controller, context _: Context) {}

    final class Controller: UIViewController, UIGestureRecognizerDelegate {
        private static let edge: CGFloat = 44

        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            MapProbe.mark("Sheet root visible")
            guard let navigationController else { return }
            var swipes = [navigationController.interactivePopGestureRecognizer]
            if #available(iOS 26.0, *) {
                swipes.append(navigationController.interactiveContentPopGestureRecognizer)
            }
            for swipe in swipes {
                swipe?.delegate = self
            }
        }

        func gestureRecognizerShouldBegin(_ swipe: UIGestureRecognizer) -> Bool {
            (navigationController?.viewControllers.count ?? 0) > 1 && swipe.location(in: swipe.view).x < Self.edge
        }
    }
}
