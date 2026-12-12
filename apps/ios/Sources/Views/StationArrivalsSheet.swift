import SwiftUI
import TipKit

/// A station's screen in the map's sheet: `StopArrivalsView` under a pinned
/// header with the station's name, its star and Lock Screen marks, one "…"
/// menu and the X. Its peek is that header as the pill. Opening it puts the
/// station on the Lock Screen (Settings can turn that off) and the map says
/// so for a moment.
struct StationArrivalsSheet: View {
    let station: PlainStop
    let onSelect: (StopArrival) -> Void
    /// Back to the screen this one was pushed from; nil when it's the first.
    let onBack: (() -> Void)?
    let onClose: () -> Void
    /// The buses heading here changed: the map shows only those.
    let onVehicles: (Set<String>) -> Void
    /// The lines stopping here changed: the map draws their routes faintly.
    /// None while Settings has that off.
    let onLines: (Set<StationRouteKey>) -> Void

    static let opensOnLockScreenKey = "pref.stationOnLockScreen"
    static let showsLinesOnMapKey = "pref.stationLinesOnMap"

    @State private var model = StopArrivalsModel()
    @Environment(FavoriteStationsStore.self) private var favoriteStations
    @AppStorage(Self.opensOnLockScreenKey) private var opensOnLockScreen = true
    @State private var scrolled = false
    @State private var isPill = false
    /// Presenting lays the sheet out pill-short before its detent: the header
    /// follows the height once it has been seen at medium, where a station opens.
    @State private var followsHeight = false
    /// Opening goes to the Lock Screen once per screen, not on every return to it.
    @State private var didOpen = false

    private var actions: StationActions {
        StationActions(station: station, favoriteStations: favoriteStations)
    }

    var body: some View {
        let _: Void = RenderProbe.hit("StationArrivalsSheet")
        ZStack {
            Color(.systemGroupedBackground).ignoresSafeArea()
            StopArrivalsView(
                stopId: station.stopId,
                model: model,
                onSelect: onSelect,
                scrolled: $scrolled,
                boardTitle: station.stopName
            )
        }
        // one slab under both header forms: their crossfade never lets the rows
        // show through
        .pinnedSheetHeader { header }
        .onGeometryChange(for: Bool.self) { $0.size.height < SheetPill.steadyShapeMinHeight } action: { pill in
            if followsHeight {
                isPill = pill
            } else if !pill {
                followsHeight = true
            }
        }
        .animation(DS.Motion.snappy, value: isPill)
        .background { StationOnMap(model: model, onVehicles: onVehicles, onLines: onLines) }
        .onAppear(perform: openOnLockScreen)
    }

    private func openOnLockScreen() {
        guard !didOpen else { return }
        didOpen = true
        // without Busu+ it would open the paywall on every station: it just doesn't
        guard opensOnLockScreen, actions.canWatch, !actions.isLocked, !actions.isWatching else { return }
        actions.toggleWatching()
        LockScreenAnnouncement.shared.show(station)
    }

    /// The map is saying this station just went on the Lock Screen: the mark
    /// joins the name once it stops.
    private var isAnnounced: Bool {
        LockScreenAnnouncement.shared.shown?.stopId == station.stopId
    }

    private var header: some View {
        SheetHeader(scrolled: scrolled && !isPill, compact: isPill) {
            HeaderBackButton(action: onBack)
        } title: {
            title
        } trailing: {
            trailing
        }
    }

    private var title: some View {
        StationTitle(
            name: station.stopName,
            isFavorite: actions.isFavorite,
            isOnLockScreen: actions.isWatching && !isAnnounced
        )
    }

    @ViewBuilder
    private var trailing: some View {
        StationActionsMenu(actions: actions, showsLockScreenTip: actions.isWatching && !isAnnounced)
        HeaderCloseButton(action: onClose)
    }
}

/// Tells the map which buses and lines the station has. The feed is read
/// here, so a bus coming nearer redraws this and not the screen.
private struct StationOnMap: View {
    let model: StopArrivalsModel
    let onVehicles: (Set<String>) -> Void
    let onLines: (Set<StationRouteKey>) -> Void

    @AppStorage(StationArrivalsSheet.showsLinesOnMapKey) private var showsLinesOnMap = true

    var body: some View {
        Color.clear
            .onChange(of: model.liveVehicleIds, initial: true) { _, vehicleIds in
                if let vehicleIds {
                    onVehicles(vehicleIds)
                }
            }
            .onChange(of: lineRoutes, initial: true) { _, routes in onLines(routes) }
    }

    private var lineRoutes: Set<StationRouteKey> {
        guard showsLinesOnMap else { return [] }
        return Set(model.lines(at: .now).map { line in
            StationRouteKey(routeId: line.routeId, tripId: line.tripId, routeType: line.routeType)
        })
    }
}

/// The station's name on one line, so a back chevron never pushes it onto
/// two, then its marks: the star while it's a favourite, the Lock Screen glyph
/// while it's there.
struct StationTitle: View {
    let name: String
    let isFavorite: Bool
    let isOnLockScreen: Bool

    var body: some View {
        HStack(spacing: DS.Space.s) {
            Text(name)
                .font(.title.weight(.bold))
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            if isFavorite {
                FavoriteStarGlyph(isFavorite: true, outline: .yellow)
                    .frame(width: 22, height: 22)
                    .accessibilityHidden(true)
            }
            if isOnLockScreen {
                Image(systemName: "platter.filled.bottom.iphone")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(Color.brandAccent)
                    .transition(.scale.combined(with: .opacity))
                    .accessibilityLabel("On your Lock Screen")
            }
        }
        .animation(DS.Motion.snappy, value: isOnLockScreen)
    }
}

/// The station's favourite and Lock Screen switches.
@MainActor
struct StationActions {
    let station: PlainStop
    let favoriteStations: FavoriteStationsStore

    private var liveActivities: LiveActivityController {
        .shared
    }

    var isFavorite: Bool {
        favoriteStations.isFavorite(station.stopId)
    }

    var canWatch: Bool {
        liveActivities.areEnabled
    }

    var isWatching: Bool {
        liveActivities.watchedStopId == station.stopId
    }

    /// Busu+ only after the gift: watching opens the paywall instead.
    var isLocked: Bool {
        liveActivities.isLocked
    }

    func toggleFavorite() {
        favoriteStations.toggle(stopId: station.stopId, name: station.stopName)
    }

    func toggleWatching() {
        if isWatching {
            liveActivities.stopWatching()
            LockScreenAnnouncement.shared.dismiss()
        } else {
            liveActivities.watch(stopId: station.stopId, stopName: station.stopName)
        }
    }
}

/// Favourite, Lock Screen and Google Maps behind one "…" button. Only a tap
/// here buzzes, not the Lock Screen switching on as the station opens.
private struct StationActionsMenu: View {
    let actions: StationActions
    /// The station is on the Lock Screen and the map has finished saying so.
    let showsLockScreenTip: Bool

    @Environment(\.openURL) private var openURL
    @State private var taps = 0

    var body: some View {
        Menu {
            Button(
                actions.isFavorite ? "Remove favorite" : "Add favorite",
                systemImage: actions.isFavorite ? "star.slash" : "star"
            ) {
                taps += 1
                actions.toggleFavorite()
            }
            if actions.canWatch {
                Button {
                    taps += 1
                    actions.toggleWatching()
                } label: {
                    Label(
                        actions.isWatching ? "Remove from Lock Screen" : "Show on Lock Screen",
                        systemImage: "platter.filled.bottom.iphone"
                    )
                    PlusMenuTag(isShown: actions.isLocked && !actions.isWatching)
                }
            }
            if let url = actions.station.googleMapsURL {
                Button("Open in Google Maps", systemImage: "map") {
                    taps += 1
                    openURL(url)
                }
            }
        } label: {
            Image(systemName: "ellipsis")
                .font(.system(size: 17, weight: .semibold))
                .frame(width: 30, height: 30)
        }
        .tint(.primary)
        .glassCircleButton()
        .accessibilityLabel("More")
        .popoverTip(showsLockScreenTip ? LockScreenTip() : nil, arrowEdge: .top)
        .tipViewStyle(PlainTipStyle())
        .sensoryFeedback(.selection, trigger: taps)
    }
}
