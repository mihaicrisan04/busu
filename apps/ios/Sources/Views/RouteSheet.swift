import CoreLocation
import SwiftUI

/// How far the route sheet has risen off its peek detent, as the bottom
/// fade's 0…1 progress. Observable on purpose: only the fade reads it, so a
/// drag doesn't re-render the sheet. `isCompact` flips once, when the sheet is
/// too short for its full header. A drag reports the height every frame and
/// the progress follows it as is; a release reports one jump to the detent,
/// and that step is animated.
@MainActor @Observable
final class SheetRise {
    private(set) var fade: Double = 1
    private(set) var isCompact = false
    @ObservationIgnored private var lastHeight: CGFloat = .infinity
    /// A height change bigger than a drag frame can produce: a snap.
    private static let jump: CGFloat = 24

    @ObservationIgnored var peek: CGFloat = 0 {
        didSet { update() }
    }

    @ObservationIgnored var height: CGFloat = .infinity {
        didSet { update() }
    }

    @ObservationIgnored private let fadeRise: ClosedRange<CGFloat>
    @ObservationIgnored private let compactBelow: CGFloat

    /// `fade` is points risen above the peek; `compactBelow` is a sheet height.
    init(fade: ClosedRange<CGFloat>, compactBelow: CGFloat) {
        fadeRise = fade
        self.compactBelow = compactBelow
    }

    private func update() {
        let snapped = abs(height - lastHeight) > Self.jump
        // the change belongs to the low end of the snap, where the sheet is
        // near its peek: late on the way down, early on the way up
        let settle: Animation = height < lastHeight ? .easeIn(duration: 0.45) : .easeOut(duration: 0.35)
        lastHeight = height
        if snapped {
            withAnimation(settle) { apply() }
        } else {
            apply()
        }
    }

    private func apply() {
        let rise = height - peek
        let fade = Self.progress(rise, through: fadeRise)
        let compact = height < compactBelow
        if fade != self.fade {
            self.fade = fade
        }
        if compact != isCompact {
            isCompact = compact
        }
    }

    private static func progress(_ rise: CGFloat, through range: ClosedRange<CGFloat>) -> Double {
        min(max((rise - range.lowerBound) / (range.upperBound - range.lowerBound), 0), 1)
    }
}

/// A line's screen in the map's sheet, whether it was opened by a bus, a
/// station's row, a connection, Search or Schedules. Shows one direction at a time; a route view flips
/// directions via the title menu, the timetable's swap button or its wheel
/// (both directions are preloaded, so it's instant). Tapping a stop hands it
/// to the host, which opens that station.
///
/// Equatable on what it shows, so the map's side of a line loading (its
/// shape, the camera) never redraws it. The actions are left out of the
/// comparison: they must only reach what outlives a redraw (the view model,
/// the stores), never a value captured from one.
struct RouteSheet: View, Equatable {
    let selection: RouteSelection
    let route: Route?
    let bundle: RouteBundle?
    /// The tapped bus while it's in the live feed. Its position is read where
    /// it's drawn (`LiveBus`), so a moving bus redraws the stops, not the sheet.
    let liveVehicleId: String?
    /// Stops per directionId — one entry for a live bus, both for a route view.
    let directionStops: [Int: [PlainStopWithTime]]
    let stopRoutes: [Int: [ConnectingRoute]]
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    /// Back to the screen this one was pushed from; nil when it's the first.
    let onBack: (() -> Void)?
    let onClose: () -> Void
    let onSelectRoute: (Int) -> Void
    let onSelectStop: (PlainStopWithTime) -> Void
    /// The sheet flipped direction — let the host re-highlight the map.
    let onDirectionChange: (Int) -> Void
    /// The peek this sheet needs (header, plus the ticket tiles when they're on)
    /// — for a host that offers a peek detent.
    let onPeekHeightChange: ((CGFloat) -> Void)?
    /// Which direction to open on (a Schedules row's current page).
    let initialDirection: Int

    @AppStorage("pref.showBuyTickets") private var showBuyTickets = true
    @State private var scrolled = false
    @State private var currentDirection: Int
    @State private var timetableDay: ServiceDay = .current
    /// Where each direction's timetable drum rests, by direction; a missing
    /// entry follows now. Only the timetable reads it.
    @State private var timetableAnchors: [Int: Int] = [:]
    @State private var rise = SheetRise(fade: Self.fadeRise, compactBelow: SheetPill.steadyShapeMinHeight)
    @State private var headerHeight: CGFloat = 0
    @State private var ticketsHeight: CGFloat = 0
    @State private var bottomInset: CGFloat = 0

    init(
        selection: RouteSelection,
        route: Route?,
        bundle: RouteBundle?,
        liveVehicleId: String?,
        directionStops: [Int: [PlainStopWithTime]],
        stopRoutes: [Int: [ConnectingRoute]],
        schedule: [PlainSchedule],
        isLoading: Bool,
        isFavorite: Bool,
        onToggleFavorite: @escaping () -> Void,
        onBack: (() -> Void)? = nil,
        onClose: @escaping () -> Void,
        onSelectRoute: @escaping (Int) -> Void,
        onSelectStop: @escaping (PlainStopWithTime) -> Void,
        onDirectionChange: @escaping (Int) -> Void,
        onPeekHeightChange: ((CGFloat) -> Void)? = nil,
        initialDirection: Int
    ) {
        self.selection = selection
        self.route = route
        self.bundle = bundle
        self.liveVehicleId = liveVehicleId
        let override = StateOverride.current
        self.directionStops = override.holdLoading ? [:] : directionStops
        self.stopRoutes = stopRoutes
        self.schedule = override.holdLoading || override.forceEmpty ? [] : schedule
        self.isLoading = isLoading || override.holdLoading
        self.isFavorite = isFavorite
        self.onToggleFavorite = onToggleFavorite
        self.onBack = onBack
        self.onClose = onClose
        self.onSelectRoute = onSelectRoute
        self.onSelectStop = onSelectStop
        self.onDirectionChange = onDirectionChange
        self.onPeekHeightChange = onPeekHeightChange
        self.initialDirection = initialDirection
        _currentDirection = State(initialValue: initialDirection)
    }

    nonisolated static func == (lhs: RouteSheet, rhs: RouteSheet) -> Bool {
        lhs.selection == rhs.selection && lhs.route == rhs.route && lhs.bundle == rhs.bundle
            && lhs.liveVehicleId == rhs.liveVehicleId && lhs.directionStops == rhs.directionStops
            && lhs.stopRoutes == rhs.stopRoutes && lhs.schedule == rhs.schedule
            && lhs.isLoading == rhs.isLoading && lhs.isFavorite == rhs.isFavorite
            && lhs.initialDirection == rhs.initialDirection && (lhs.onBack == nil) == (rhs.onBack == nil)
    }

    private var isLiveBus: Bool {
        liveVehicleId != nil
    }

    /// The direction to render. A live bus follows its own direction (resolved once
    /// the bundle loads, so it isn't stuck on the stale initial state); a route view
    /// follows the toggle.
    private var displayDirection: Int {
        isLiveBus ? busDirection : currentDirection
    }

    var body: some View {
        let _: Void = RenderProbe.hit("RouteSheet")
        ZStack {
            Color(.systemGroupedBackground).ignoresSafeArea()
            routeContent
                // the rows draw past the bottom edge to fade there, but stop at the
                // top: rows scrolled off it would otherwise ride a closing
                // full-screen cover down over the page beneath
                .mask(alignment: .top) {
                    Rectangle().padding(.bottom, -bottomInset)
                }
        }
        // pinned opaque header in place of the nav bar — content scrolls under
        // it, never through it. Always at its ideal height, so the peek measured
        // from it can't depend on the detent it sets. One slab under both header
        // forms: their crossfade never lets the rows show through
        .safeAreaInset(edge: .top, spacing: 0) {
            ZStack(alignment: .top) { header }
                .fixedSize(horizontal: false, vertical: true)
                .background(Color(.systemGroupedBackground))
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { rise.height = $0 }
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: { bottomInset = $0 }
        .animation(.easeInOut(duration: 0.25), value: displayDirection)
        .animation(DS.Motion.snappy, value: rise.isCompact)
        .onChange(of: peekHeight, initial: true) { _, height in
            if let height {
                rise.peek = height
            }
        }
        // the title can re-wrap as the line loads: the detent moves once it settles
        .task(id: peekHeight) {
            guard let peekHeight else { return }
            try? await Task.sleep(for: .milliseconds(150))
            if !Task.isCancelled {
                onPeekHeightChange?(peekHeight)
            }
        }
    }

    private var routeContent: some View {
        ScrollView {
            VStack(spacing: DS.Space.l) {
                sections
                lastUpdatedFooter
            }
            .padding(.top, DS.Space.s)
            .padding(.bottom, Self.bottomFade + DS.Space.s)
        }
        // the header's hairline — a Bool so this only fires on the flip, and
        // past a point: the inset settles a fraction off the offset while the
        // header changes form
        .onScrollGeometryChange(for: Bool.self) { geo in
            geo.contentOffset.y + geo.contentInsets.top > 1
        } action: { _, isScrolled in
            scrolled = isScrolled
        }
        // rows dissolve into the sheet's bottom edge; the peek drops the fade
        // only when it ends at the ticket tiles
        .modifier(RisingFade(
            rise: rise, height: Self.bottomFade, overhang: bottomInset, liftsAtPeek: showBuyTickets
        ))
    }

    /// Tickets lead, then the timetable; the stops rail always sits last — riders
    /// reach for a ticket and a glance at the schedule, not the stop list.
    /// The timetable bleeds full width (its hairlines run edge to edge); the
    /// other sections keep the page's horizontal inset themselves.
    @ViewBuilder
    private var sections: some View {
        let dir = displayDirection
        if showBuyTickets {
            buyTicketsSection
                .padding(.horizontal)
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { ticketsHeight = $0 }
        }
        timetableSection(dir)
        // crossfades on a direction flip, overlapping rather than stacking
        ZStack(alignment: .top) {
            stopsSection(dir)
                .id(dir)
                .transition(.opacity)
        }
        .padding(.horizontal)
    }

    // MARK: - Peek

    /// Height of the bottom dissolve, measured from the sheet's bottom edge.
    private static let bottomFade = StopArrivalsView.bottomFade
    /// The fade is in within the first few points of rise off the peek: what
    /// enters under the ticket tiles must already be dissolving, and a longer
    /// ramp let the next section flash lit before it dimmed.
    private static let fadeRise: ClosedRange<CGFloat> = 0 ... DS.Space.xs

    /// With the ticket tiles on, the peek shows the header and the tiles,
    /// ending one `DS.Space.l` under them: the inset the close button keeps
    /// from the top corner, so they sit concentric in the sheet. The sheet's
    /// bottom safe area counts towards it. Nil until measured. With the tiles
    /// off, the peek is the pill: just the compact header.
    private var peekHeight: CGFloat? {
        guard showBuyTickets else { return SheetPill.detent }
        guard headerHeight > 0, ticketsHeight > 0 else { return nil }
        let content = headerHeight + DS.Space.s + ticketsHeight
        return max((content + DS.Space.l - bottomInset).rounded(.up), SheetPill.steadyShapeMinHeight)
    }

    // MARK: - Direction flip (tap the title → glass menu of the two directions)

    /// The title doubles as a direction picker only for a route view (no live bus)
    /// with a second direction.
    private var showDirectionMenu: Bool {
        !isLiveBus && otherDirection != nil
    }

    /// Drives the direction `Picker` in the title menu — flips the rendered
    /// direction and re-highlights the map.
    private var directionSelection: Binding<Int> {
        Binding(
            get: { currentDirection },
            set: { newValue in
                currentDirection = newValue
                onDirectionChange(newValue)
            }
        )
    }

    /// The live bus's direction, resolved from the loaded bundle (falls back to the
    /// initial direction before it arrives).
    private var busDirection: Int {
        bundle?.activeTrip?.directionId ?? initialDirection
    }

    private var allDirections: [Int] {
        if let trips = bundle?.trips, !trips.isEmpty {
            return Array(Set(trips.map(\.directionId))).sorted()
        }
        return directionStops.keys.sorted()
    }

    private var otherDirection: Int? {
        let dirs = allDirections
        guard dirs.count > 1 else { return nil }
        return dirs.first { $0 != currentDirection }
    }

    // MARK: - Header (pinned: badge · "origin to destination" · close)

    @ViewBuilder
    private var header: some View {
        if rise.isCompact {
            SheetHeader(scrolled: false, compact: true) {
                HeaderBackButton(action: onBack)
                badge
            } title: {
                compactTitle
            } trailing: {
                HeaderCloseButton(action: onClose)
            }
        } else {
            SheetHeader(scrolled: scrolled) {
                HeaderBackButton(action: onBack)
                badge
            } title: {
                title
            } trailing: {
                HeaderCloseButton(action: onClose)
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { headerHeight = $0 }
        }
    }

    private var badge: some View {
        LineNumber(shortName: selection.shortName, color: selection.color, size: 28)
            .fixedSize()
    }

    /// The route title doubles as the direction picker for a route view with a
    /// second direction; a live bus just states where it's headed.
    @ViewBuilder
    private var title: some View {
        if showDirectionMenu {
            Menu {
                Picker("Direction", selection: directionSelection) {
                    ForEach(allDirections, id: \.self) { dir in
                        Text(headsign(dir)).tag(dir)
                    }
                }
            } label: {
                // rebuilt per direction so the label lays out at its new size
                // instead of resizing in place, and fades in alone so the two titles
                // never overlap mid-flip
                routeTitle(displayDirection, interactive: true)
                    .id(displayDirection)
                    .transition(.asymmetric(insertion: .opacity, removal: .identity))
            }
            .tint(selection.color) // open state + picker tick in the line colour, not accent blue
            .sensoryFeedback(.selection, trigger: currentDirection)
        } else {
            routeTitle(displayDirection, interactive: false)
        }
    }

    /// The pill's title: where this direction is headed, on one line. The
    /// direction menu still hangs off it for a route view.
    @ViewBuilder
    private var compactTitle: some View {
        if showDirectionMenu {
            Menu {
                Picker("Direction", selection: directionSelection) {
                    ForEach(allDirections, id: \.self) { dir in
                        Text(headsign(dir)).tag(dir)
                    }
                }
            } label: {
                destinationText(displayDirection)
                    .foregroundStyle(selection.color)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .tint(selection.color)
        } else {
            destinationText(displayDirection)
                .foregroundStyle(selection.color)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    /// "to Destination", the joining word light; the headsign alone before
    /// the stops load.
    private func destinationText(_ dir: Int) -> Text {
        guard let endpoints = directionEndpoints(dir) else {
            return Text(headsign(dir))
        }
        return Text("to").fontWeight(.regular) + Text(" ") + Text(endpoints.destination)
    }

    /// Font and scaling come from `SheetHeader`; the title takes the full width
    /// so long stop names wrap instead of truncating (and the whole row is the
    /// menu's tap target). Always two lines tall, so flipping direction or the
    /// stops loading never resizes the header.
    private func routeTitle(_ dir: Int, interactive: Bool) -> some View {
        HStack(spacing: DS.Space.xs) {
            routeText(dir)
                .lineLimit(2, reservesSpace: true)
                .foregroundStyle(selection.color)
                .multilineTextAlignment(.leading)
            if interactive {
                Image(systemName: "chevron.down")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// "Origin to Destination" — the endpoints bold, the joining word light.
    /// Falls back to the headsign alone before the stops load.
    private func routeText(_ dir: Int) -> Text {
        guard let endpoints = directionEndpoints(dir) else {
            return Text(headsign(dir))
        }
        return Text(endpoints.origin)
            + Text(" ")
            + Text("to").fontWeight(.regular)
            + Text(" ")
            + Text(endpoints.destination)
    }

    private func headsign(_ dir: Int) -> String {
        bundle?.trips.first { $0.directionId == dir }?.tripHeadsign
            ?? directionStops[dir]?.last?.stopName
            ?? bundle?.route.routeLongName
            ?? route?.longName
            ?? selection.typeLabel
    }

    // MARK: - Sections (composed from extracted component views)

    /// Hero ticket shortcuts — buying a ticket is the top job on this screen.
    private var buyTicketsSection: some View {
        BuyTicketsSection(
            shortName: selection.shortName,
            color: selection.color,
            routeType: selection.routeType
        )
    }

    private func stopsSection(_ dir: Int) -> some View {
        LiveBus(id: liveVehicleId) { vehicle in
            StopsSection(
                stops: directionStops[dir] ?? [],
                isLoading: isLoading,
                color: selection.color,
                routeId: selection.routeId,
                vehicle: vehicle,
                stopRoutes: stopRoutes,
                onSelectRoute: onSelectRoute,
                onSelectStop: onSelectStop
            )
            .equatable()
        }
    }

    // MARK: - Timetable

    /// The wheel's columns: every direction for a route view, just its own
    /// for a live bus.
    private var timetableDirections: [TimetableDirection] {
        let dirs = isLiveBus ? [displayDirection] : allDirections.isEmpty ? [0, 1] : allDirections
        // a line whose timetable has a single column gets a single wheel; both
        // are assumed until it loads, so the wheels don't rearrange after
        let timed = dirs.filter { dir in
            schedule.contains { !$0.departures(directionId: dir).isEmpty }
        }
        // before the stops load, a direction leaves from where the other one ends
        return (timed.isEmpty ? dirs : timed).map { dir in
            let endpoints = directionEndpoints(dir)
            return TimetableDirection(
                id: dir,
                origin: endpoints?.origin ?? headsign(dir == 0 ? 1 : 0),
                destination: endpoints?.destination ?? headsign(dir)
            )
        }
    }

    private func timetableSection(_ dir: Int) -> some View {
        TimetableView(
            schedule: schedule,
            isLoading: isLoading,
            directionId: dir,
            directions: timetableDirections,
            shortName: selection.shortName,
            color: selection.color,
            day: $timetableDay,
            anchors: $timetableAnchors,
            isFavorite: isFavorite,
            onToggleFavorite: onToggleFavorite,
            onSelectDirection: { directionSelection.wrappedValue = $0 }
        )
    }

    /// Where this direction boards and terminates — the first/last stop of the
    /// displayed direction, so the header always agrees with the stops rail. The
    /// scraped timetable's terminal pair (direction 0 rides in→out, 1 out→in,
    /// matching `RouteScheduleSummary`) covers the gap before stops load.
    private func directionEndpoints(_ dir: Int) -> (origin: String, destination: String)? {
        if let stops = directionStops[dir], stops.count > 1,
           let first = stops.first?.stopName, let last = stops.last?.stopName {
            return (first, last)
        }
        guard let row = schedule.first, !row.inStopName.isEmpty, !row.outStopName.isEmpty else { return nil }
        return dir == 1
            ? (row.outStopName, row.inStopName)
            : (row.inStopName, row.outStopName)
    }

    // MARK: - Last updated footer

    /// Freshness of the live data — the tapped vehicle's last GPS fix. Absent for
    /// a plain route view (no live position to age).
    private var lastUpdatedFooter: some View {
        LiveBus(id: liveVehicleId) { vehicle in
            if let lastUpdated = vehicle?.timestamp.flatMap(Date.fromISO8601) {
                Text("Updated at \(CityClock.string(lastUpdated))")
                    .font(.caption2)
                    .fontDesign(.default)
                    .foregroundStyle(.tertiary)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.top, DS.Space.xs)
            }
        }
    }
}

/// The tapped bus as the live feed has it now, read right where it's drawn.
private struct LiveBus<Content: View>: View {
    let id: String?
    @ViewBuilder let content: (Vehicle?) -> Content

    @Environment(TransitDataRepository.self) private var repository

    var body: some View {
        content(id.flatMap { id in repository.vehicles.first { $0.id == id } })
    }
}

/// The bottom dissolve, as strong as the sheet has risen off its peek: none at
/// the peek when the ticket tiles sit on the sheet's bottom edge, full when
/// the peek cuts through content instead.
private struct RisingFade: ViewModifier {
    let rise: SheetRise
    let height: CGFloat
    let overhang: CGFloat
    let liftsAtPeek: Bool

    func body(content: Content) -> some View {
        content.bottomFade(height, overhang: overhang, strength: liftsAtPeek ? rise.fade : 1)
    }
}
