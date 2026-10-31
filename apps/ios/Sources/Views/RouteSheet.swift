import CoreLocation
import SwiftUI

/// Where the route detail is shown from — drives section order. From the map we
/// lead with stops (you tapped a moving bus and want to track it); from the
/// schedules tab we lead with the timetable (you came to read the schedule).
enum RoutePresentation: String {
    case map
    case schedules
}

/// Live scroll position of the route sheet, published per frame. A reference
/// object on purpose: only the timetable's sticky header observes it, so
/// scrolling never invalidates the rest of the sheet.
final class ScrollMetrics: ObservableObject {
    /// Visible top edge (below the nav bar) in scroll-content coordinates.
    @Published var top: CGFloat = 0
}

/// How far the route sheet has risen off its peek detent, as two 0…1
/// progresses: the bottom fade's, then the floating toolbar's. Observable on
/// purpose: only those two read it, so a drag doesn't re-render the sheet.
/// `isCompact` flips once, when the sheet is too short for its full header.
/// A drag reports the height every frame and the progresses follow it as is;
/// a release reports one jump to the detent, and that step is animated.
@MainActor @Observable
final class SheetRise {
    private(set) var fade: Double = 1
    private(set) var toolbar: Double = 1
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
    @ObservationIgnored private let toolbarRise: ClosedRange<CGFloat>
    @ObservationIgnored private let compactBelow: CGFloat

    /// The ranges are points risen above the peek; `compactBelow` is a sheet
    /// height.
    init(fade: ClosedRange<CGFloat>, toolbar: ClosedRange<CGFloat>, compactBelow: CGFloat) {
        fadeRise = fade
        toolbarRise = toolbar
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
        let toolbar = Self.progress(rise, through: toolbarRise)
        let compact = height < compactBelow
        if fade != self.fade {
            self.fade = fade
        }
        if toolbar != self.toolbar {
            self.toolbar = toolbar
        }
        if compact != isCompact {
            isCompact = compact
        }
    }

    private static func progress(_ rise: CGFloat, through range: ClosedRange<CGFloat>) -> Double {
        min(max((rise - range.lowerBound) / (range.upperBound - range.lowerBound), 0), 1)
    }
}

/// Shared detail sheet for a line — presented from the map (bus tap) and from the
/// schedules tab (route tap). Shows one direction at a time; a route view flips
/// directions via the title menu or the timetable's swap button (both directions
/// are preloaded, so it's instant).
/// Tapping a stop replaces the sheet content with that stop's detail in place (and
/// selects it on the map).
struct RouteSheet: View {
    let selection: RouteSelection
    /// The entry point — decides whether stops or the timetable lead.
    let source: RoutePresentation
    let route: Route?
    let bundle: RouteBundle?
    let vehicle: Vehicle?
    /// Stops per directionId — one entry for a live bus, both for a route view.
    let directionStops: [Int: [PlainStopWithTime]]
    let stopRoutes: [Int: [ConnectingRoute]]
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    let onClose: () -> Void
    /// Jump to the live map with this line selected — offered only when the sheet
    /// isn't already on the map (`source != .map`).
    let onShowMap: (() -> Void)?
    let onSelectRoute: (Int) -> Void
    /// The viewed stop changed — a stop opened (centre + activate its map pin) or
    /// the stop view closed (nil — clear the active pin).
    let onFocusStop: (PlainStopWithTime?) -> Void
    /// An approaching bus was tapped in a stop's arrivals — move to it (the host
    /// resolves the live vehicle and selects it).
    let onSelectArrival: (StopArrival) -> Void
    /// The sheet flipped direction — let the host re-highlight the map.
    let onDirectionChange: (Int) -> Void
    /// The peek this sheet needs (header, plus the ticket tiles when they're on)
    /// — for a host that offers a peek detent.
    let onPeekHeightChange: ((CGFloat) -> Void)?
    /// Which direction to open on (the schedules row's current page).
    let initialDirection: Int

    @AppStorage("pref.showBuyTickets") private var showBuyTickets = true
    @State private var closeFeedback = false
    @State private var scrolled = false
    @State private var stopScrolled = false
    @State private var selectedStop: PlainStopWithTime?
    @State private var currentDirection: Int
    @State private var timetableDay: ServiceDay = .current
    @State private var rise = SheetRise(
        fade: Self.fadeRise, toolbar: Self.toolbarRise, compactBelow: Self.steadyShapeMinHeight
    )
    @State private var headerHeight: CGFloat = 0
    @State private var ticketsHeight: CGFloat = 0
    @State private var bottomInset: CGFloat = 0
    /// Plain @State (not @StateObject) on purpose: only the sticky header
    /// observes it, so per-frame scroll updates don't re-render the sheet.
    @State private var scrollMetrics = ScrollMetrics()

    init(
        selection: RouteSelection,
        source: RoutePresentation,
        route: Route?,
        bundle: RouteBundle?,
        vehicle: Vehicle?,
        directionStops: [Int: [PlainStopWithTime]],
        stopRoutes: [Int: [ConnectingRoute]],
        schedule: [PlainSchedule],
        isLoading: Bool,
        isFavorite: Bool,
        onToggleFavorite: @escaping () -> Void,
        onClose: @escaping () -> Void,
        onShowMap: (() -> Void)? = nil,
        onSelectRoute: @escaping (Int) -> Void,
        onFocusStop: @escaping (PlainStopWithTime?) -> Void,
        onSelectArrival: @escaping (StopArrival) -> Void,
        onDirectionChange: @escaping (Int) -> Void,
        onPeekHeightChange: ((CGFloat) -> Void)? = nil,
        initialDirection: Int
    ) {
        self.selection = selection
        self.source = source
        self.route = route
        self.bundle = bundle
        self.vehicle = vehicle
        let override = StateOverride.current
        self.directionStops = override.holdLoading ? [:] : directionStops
        self.stopRoutes = stopRoutes
        self.schedule = override.holdLoading || override.forceEmpty ? [] : schedule
        self.isLoading = isLoading || override.holdLoading
        self.isFavorite = isFavorite
        self.onToggleFavorite = onToggleFavorite
        self.onClose = onClose
        self.onShowMap = onShowMap
        self.onSelectRoute = onSelectRoute
        self.onFocusStop = onFocusStop
        self.onSelectArrival = onSelectArrival
        self.onDirectionChange = onDirectionChange
        self.onPeekHeightChange = onPeekHeightChange
        self.initialDirection = initialDirection
        _currentDirection = State(initialValue: initialDirection)
    }

    private var isLiveBus: Bool {
        vehicle != nil
    }

    /// The direction to render. A live bus follows its own direction (resolved once
    /// the bundle loads, so it isn't stuck on the stale initial state); a route view
    /// follows the toggle.
    private var displayDirection: Int {
        isLiveBus ? busDirection : currentDirection
    }

    var body: some View {
        ZStack {
            Color(.systemGroupedBackground).ignoresSafeArea()
            if let selectedStop {
                // a tapped stop takes over the sheet in place, under the same
                // header (back chevron leading) — no nav bar to fight
                StopArrivalsView(stopId: selectedStop.stopId, onSelect: selectArrival, scrolled: $stopScrolled)
                    .id(selectedStop.stopId)
                    .transition(.move(edge: .trailing).combined(with: .opacity))
            } else {
                routeContent
                    .id(displayDirection) // crossfade the whole view on a direction change
                    .transition(.opacity)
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
        .animation(DS.Motion.snappy, value: selectedStop)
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
        // map focus + active pin follow the viewed stop (and clear on back)
        .onChange(of: selectedStop) { _, stop in
            onFocusStop(stop)
            if stop != nil {
                Telemetry.track(.stopViewed(from: .line))
            }
        }
        .onAppear {
            Telemetry.track(.lineViewed(
                line: selection.shortName, from: source, liveBus: selection.tappedVehicleId != nil
            ))
        }
    }

    private var routeContent: some View {
        ScrollViewReader { proxy in
            ScrollView {
                VStack(spacing: DS.Space.l) {
                    sections
                    lastUpdatedFooter
                }
                .padding(.top, DS.Space.s)
                .padding(.bottom, Self.toolbarClearance)
                .coordinateSpace(name: Self.contentSpace)
            }
            // live scroll position for the sticky timetable header: the visible
            // top edge (below the nav bar) in content coordinates, straight from
            // the scroll view — geometry-reader pin math went stale on rebuilds
            .onScrollGeometryChange(for: CGFloat.self) { geo in
                geo.contentOffset.y + geo.contentInsets.top
            } action: { _, top in
                scrollMetrics.top = top
            }
            // the header's hairline — a Bool so this only fires on the flip
            .onScrollGeometryChange(for: Bool.self) { geo in
                geo.contentOffset.y + geo.contentInsets.top > 0
            } action: { _, isScrolled in
                scrolled = isScrolled
            }
            // rows dissolve under the floating bar instead of running hard into
            // it; the peek drops the fade only when it ends at the ticket tiles
            .modifier(RisingFade(
                rise: rise, height: Self.toolbarFade, overhang: bottomInset, liftsAtPeek: showBuyTickets
            ))
            .overlay(alignment: .bottom) {
                RisingToolbar(rise: rise) { bottomToolbar(proxy) }
            }
        }
    }

    /// Coordinate space of the scroll *content* — positions measured in it are
    /// unaffected by scrolling, so they can't drift.
    static let contentSpace = "routeContent"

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
        stopsSection(dir)
            .padding(.horizontal)
    }

    // MARK: - Bottom toolbar (glass icon group · solid "Next bus")

    private static let toolbarHeight: CGFloat = 44
    /// Height of the bottom dissolve, measured from the sheet's bottom edge.
    private static let toolbarFade = StopArrivalsView.bottomFade
    /// Content padding so the last rows can scroll clear of the bar and its fade.
    private static let toolbarClearance: CGFloat = toolbarFade + DS.Space.s
    /// The toolbar's footprint: its height and the padding under it.
    private static let toolbarFootprint: CGFloat = toolbarHeight + DS.Space.l
    /// The fade is in within the first few points of rise off the peek: what
    /// enters under the ticket tiles must already be dissolving, and a longer
    /// ramp let the next section flash lit before it dimmed.
    private static let fadeRise: ClosedRange<CGFloat> = 0 ... DS.Space.xs
    /// The toolbar follows once the sheet has risen enough to fit it under the
    /// ticket tiles, and is fully in one toolbar height later.
    private static let toolbarRise: ClosedRange<CGFloat> = toolbarFootprint ... toolbarFootprint + toolbarHeight
    /// Between about 110 and 75 points iOS 26 re-shapes a sheet as it shrinks:
    /// first edge-attached, then a floating pill 28 points in from every edge.
    /// A peek with content stays above the band; the header-only peek sits
    /// below it, as the pill.
    private static let steadyShapeMinHeight: CGFloat = 120
    /// The pill's detent, so the drawn pill is exactly the compact header.
    private static let pillDetent: CGFloat = SheetPill.height + SheetPill.detentSlack

    /// With the ticket tiles on, the peek shows the header and the tiles,
    /// ending one `DS.Space.l` under them: the inset the close button keeps
    /// from the top corner, so they sit concentric in the sheet. The sheet's
    /// bottom safe area counts towards it. Nil until measured. With the tiles
    /// off, the peek is the pill: just the compact header.
    private var peekHeight: CGFloat? {
        guard showBuyTickets else { return Self.pillDetent }
        guard headerHeight > 0, ticketsHeight > 0 else { return nil }
        let content = headerHeight + DS.Space.s + ticketsHeight
        return max((content + DS.Space.l - bottomInset).rounded(.up), Self.steadyShapeMinHeight)
    }

    /// Floats above the content Flighty-style at the medium and large detents:
    /// the secondary actions as monochrome icons on one glass capsule, the one
    /// primary action ("Next bus" — scrolls to the timetable, which highlights
    /// the next departure) as a solid line-coloured capsule. The header stays
    /// identity-only.
    private func bottomToolbar(_ proxy: ScrollViewProxy) -> some View {
        TimelineView(.everyMinute) { context in
            GlassRow(spacing: DS.Space.m) {
                HStack(spacing: DS.Space.m) {
                    if swapDirection != nil || mapAction != nil {
                        iconGroup
                    }
                    Spacer(minLength: 0)
                    if hasNextBus(at: context.date) {
                        nextBusButton(proxy)
                    }
                }
            }
        }
        .padding(.horizontal)
        .padding(.bottom, DS.Space.l)
    }

    /// Only when there is a next bus to land on: a departure still to come today
    /// in this direction, or the live bus the sheet was opened for.
    private func hasNextBus(at date: Date) -> Bool {
        isLiveBus || nextDepartureToday(at: date) != nil
    }

    private func nextBusButton(_ proxy: ScrollViewProxy) -> some View {
        Button {
            scrollToNextDeparture(proxy)
        } label: {
            Label("Next bus", systemImage: "clock.fill")
                .font(.headline)
                .foregroundStyle(.white)
                .padding(.horizontal, DS.Space.l)
                .frame(height: Self.toolbarHeight)
                .background(selection.color, in: .capsule)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel("Scroll to the next departure")
    }

    /// "View on map" — only off the map, and only when the host can show it.
    private var mapAction: (() -> Void)? {
        source == .map ? nil : onShowMap
    }

    /// Direction swap and map jump, each when it applies. The favourite star
    /// lives on the timetable's title row.
    private var iconGroup: some View {
        HStack(spacing: 0) {
            if let swapDirection {
                toolbarIcon("arrow.up.arrow.down", "Swap direction", action: swapDirection)
            }
            if let mapAction {
                toolbarIcon("map.fill", "View on map", action: mapAction)
            }
        }
        .padding(.horizontal, DS.Space.xs)
        .modifier(GlassCapsule())
    }

    private func toolbarIcon(
        _ systemImage: String,
        _ label: LocalizedStringKey,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.body.weight(.semibold))
                .foregroundStyle(.primary)
                .frame(width: Self.toolbarHeight, height: Self.toolbarHeight)
                .contentShape(.rect)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(label)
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
        if let selectedStop {
            SheetHeader(scrolled: stopScrolled, compact: rise.isCompact) {
                HeaderGlassButton(systemImage: "chevron.left") { self.selectedStop = nil }
                    .accessibilityLabel("Back to the line")
            } title: {
                Text(selectedStop.stopName)
            } trailing: {
                closeButton
            }
        } else if rise.isCompact {
            SheetHeader(scrolled: false, compact: true) {
                badge
            } title: {
                compactTitle
            } trailing: {
                closeButton
            }
        } else {
            SheetHeader(scrolled: scrolled) {
                badge
            } title: {
                title
            } trailing: {
                closeButton
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { headerHeight = $0 }
        }
    }

    private var closeButton: some View {
        HeaderGlassButton(systemImage: "xmark") {
            closeFeedback.toggle()
            onClose()
        }
        .sensoryFeedback(.impact, trigger: closeFeedback)
        .accessibilityLabel("Close")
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

    /// Font, line limit and scaling come from `SheetHeader`; the title takes the
    /// full width so long stop names wrap instead of truncating (and the whole
    /// row is the menu's tap target).
    private func routeTitle(_ dir: Int, interactive: Bool) -> some View {
        HStack(spacing: DS.Space.xs) {
            routeText(dir)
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
        StopsSection(
            stops: directionStops[dir] ?? [],
            isLoading: isLoading,
            color: selection.color,
            routeId: selection.routeId,
            vehicle: vehicle,
            stopRoutes: stopRoutes,
            onSelectRoute: onSelectRoute,
            onSelectStop: selectStop
        )
    }

    /// Show the stop's arrivals in place. The map focus (centre + active pin)
    /// follows `selectedStop` via `onChange`.
    private func selectStop(_ stop: PlainStopWithTime) {
        selectedStop = stop
    }

    /// A bus in the stop's arrivals was tapped — back to the line and move to
    /// that bus. Clearing `selectedStop` matters when the bus is on the same
    /// line (the sheet isn't re-presented, so it must return to route content
    /// here).
    private func selectArrival(_ arrival: StopArrival) {
        selectedStop = nil
        onSelectArrival(arrival)
    }

    // MARK: - Timetable

    /// Scroll anchor for the timetable section as a whole — the "Next bus"
    /// fallback when today has no departures left.
    private let timetableAnchor = "timetable"

    /// "Next bus" tap: land the timetable on today's next departure — flip the
    /// day tab back to today first, then centre the hour row holding it (the
    /// row TimetableView highlights). Falls back to the section top when
    /// today's service is done.
    private func scrollToNextDeparture(_ proxy: ScrollViewProxy) {
        timetableDay = .current
        let hour = nextDepartureToday(at: .now)?.hour
        Task { @MainActor in
            withAnimation(DS.Motion.snappy) {
                if let hour {
                    proxy.scrollTo(TimetableView.hourAnchor(hour), anchor: .center)
                } else {
                    proxy.scrollTo(timetableAnchor, anchor: .top)
                }
            }
        }
    }

    private func nextDepartureToday(at date: Date) -> Departure? {
        schedule
            .first { $0.serviceDay == ServiceDay.current.rawValue }?
            .departures(directionId: displayDirection)
            .first { $0.minutesOfDay >= date.minutesOfDay }
    }

    private func timetableSection(_ dir: Int) -> some View {
        TimetableView(
            schedule: schedule,
            isLoading: isLoading,
            directionId: dir,
            shortName: selection.shortName,
            routeType: selection.routeType,
            color: selection.color,
            day: $timetableDay,
            scrollMetrics: scrollMetrics,
            isFavorite: isFavorite,
            onToggleFavorite: onToggleFavorite
        )
        .id(timetableAnchor)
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

    /// The floating "Direction" button's action — same flip as the title menu;
    /// nil (button hidden) for a live bus or a single-direction route.
    private var swapDirection: (() -> Void)? {
        guard !isLiveBus, let other = otherDirection else { return nil }
        return { directionSelection.wrappedValue = other }
    }

    // MARK: - Last updated footer

    /// Freshness of the live data — the tapped vehicle's last GPS fix. Absent for
    /// a plain route view (no live position to age).
    private var lastUpdated: Date? {
        guard let timestamp = vehicle?.timestamp else { return nil }
        return Date.fromISO8601(timestamp)
    }

    @ViewBuilder
    private var lastUpdatedFooter: some View {
        if let lastUpdated {
            Text("Updated at \(lastUpdated, format: .dateTime.hour().minute())")
                .font(.caption2)
                .fontDesign(.default)
                .foregroundStyle(.tertiary)
                .frame(maxWidth: .infinity, alignment: .center)
                .padding(.top, DS.Space.xs)
        }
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

/// The floating toolbar, faded and lifted in with the sheet's rise; out of the
/// way (no taps, no VoiceOver) at the peek.
private struct RisingToolbar<Content: View>: View {
    let rise: SheetRise
    @ViewBuilder let content: Content

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let progress = rise.toolbar
        content
            .opacity(progress)
            .offset(y: reduceMotion ? 0 : (1 - progress) * DS.Space.m)
            .allowsHitTesting(progress > 0.5)
            .accessibilityHidden(progress == 0)
    }
}
