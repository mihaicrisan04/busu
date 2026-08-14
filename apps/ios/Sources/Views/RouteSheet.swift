import CoreLocation
import SwiftUI

/// Where the route detail is shown from — drives section order. From the map we
/// lead with stops (you tapped a moving bus and want to track it); from the
/// schedules tab we lead with the timetable (you came to read the schedule).
enum RoutePresentation {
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
    let route: LocalRoute?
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
    /// Which direction to open on (the schedules row's current page).
    let initialDirection: Int

    @AppStorage("floatingButtonLabels") private var floatingButtonLabels = true
    @State private var closeFeedback = false
    @State private var selectedStop: PlainStopWithTime?
    @State private var currentDirection: Int
    @State private var timetableDay: ServiceDay = .current
    /// Plain @State (not @StateObject) on purpose: only the sticky header
    /// observes it, so per-frame scroll updates don't re-render the sheet.
    @State private var scrollMetrics = ScrollMetrics()

    init(
        selection: RouteSelection,
        source: RoutePresentation,
        route: LocalRoute?,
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
        initialDirection: Int
    ) {
        self.selection = selection
        self.source = source
        self.route = route
        self.bundle = bundle
        self.vehicle = vehicle
        self.directionStops = directionStops
        self.stopRoutes = stopRoutes
        self.schedule = schedule
        self.isLoading = isLoading
        self.isFavorite = isFavorite
        self.onToggleFavorite = onToggleFavorite
        self.onClose = onClose
        self.onShowMap = onShowMap
        self.onSelectRoute = onSelectRoute
        self.onFocusStop = onFocusStop
        self.onSelectArrival = onSelectArrival
        self.onDirectionChange = onDirectionChange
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
        NavigationStack {
            ZStack {
                Color(.systemGroupedBackground).ignoresSafeArea()
                routeContent
                    .id(displayDirection) // crossfade the whole view on a direction change
                    .transition(.opacity)
            }
            // animate only the content crossfade — scoping it here keeps the nav
            // bar title swapping cleanly instead of zooming in from offscreen
            .animation(.easeInOut(duration: 0.25), value: displayDirection)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            // a tapped stop pushes as a child — the native back arrow returns
            // to the line view it came from
            .navigationDestination(item: $selectedStop) { stop in
                stopDestination(stop)
            }
            // map focus + active pin follow the viewed stop (and clear on back)
            .onChange(of: selectedStop) { _, stop in onFocusStop(stop) }
        }
    }

    private func stopDestination(_ stop: PlainStopWithTime) -> some View {
        ZStack {
            Color(.systemGroupedBackground).ignoresSafeArea()
            StopArrivalsView(stopId: stop.stopId, onSelect: selectArrival)
        }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Text(stop.stopName)
                    .font(.headline)
                    .lineLimit(1)
            }
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    closeFeedback.toggle()
                    onClose()
                } label: {
                    Image(systemName: "xmark")
                }
                .sensoryFeedback(.impact, trigger: closeFeedback)
                .accessibilityLabel("Close")
            }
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
                .padding(.bottom, DS.Space.xl)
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
            .overlay(alignment: .bottomTrailing) { floatingButtons(proxy) }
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
        buyTicketsSection
            .padding(.horizontal)
        directionSection(dir)
            .padding(.horizontal)
        timetableSection(dir)
        stopsSection(dir)
            .padding(.horizontal)
    }

    /// Floating glass button group — a native-style vertical stack anchored
    /// bottom-trailing so both actions are one tap away at any scroll depth:
    /// "Next bus" scrolls to the timetable (which highlights the next
    /// departure), "Map" jumps to the live map when the sheet isn't already on
    /// it. Labels are a user preference (Settings → Appearance).
    private func floatingButtons(_ proxy: ScrollViewProxy) -> some View {
        let hasNextBus = !schedule.isEmpty
        let hasSwap = swapDirection != nil
        let showMap = source != .map && onShowMap != nil
        return VStack(spacing: 0) {
            if hasNextBus {
                groupButton(icon: "clock.fill", title: "Next bus") {
                    scrollToNextDeparture(proxy)
                }
                .accessibilityLabel("Scroll to the next departure")
            }
            if let swapDirection {
                if hasNextBus {
                    groupDivider
                }
                groupButton(icon: "arrow.up.arrow.down", title: "Direction", action: swapDirection)
                    .accessibilityLabel("Swap direction")
            }
            if showMap, let onShowMap {
                if hasNextBus || hasSwap {
                    groupDivider
                }
                groupButton(icon: "map.fill", title: "Map", action: onShowMap)
                    .accessibilityLabel("View on map")
            }
        }
        .fixedSize()
        .modifier(GlassGroup())
        .transition(.opacity)
        .padding(.horizontal)
        .padding(.bottom, DS.Space.l)
    }

    private var groupDivider: some View {
        Divider()
            .padding(.horizontal, DS.Space.m)
    }

    private func groupButton(icon: String, title: LocalizedStringKey, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: DS.Space.s) {
                // fixed icon column so the stacked buttons' icons line up
                Image(systemName: icon)
                    .foregroundStyle(selection.color)
                    .frame(width: 24)
                if floatingButtonLabels {
                    Text(title)
                        .foregroundStyle(.primary)
                }
            }
            .font(.headline)
            .frame(minWidth: 52)
            .frame(height: 48)
            .padding(.horizontal, floatingButtonLabels ? DS.Space.l : 0)
            .frame(maxWidth: .infinity, alignment: floatingButtonLabels ? .leading : .center)
            .contentShape(.rect)
        }
        .buttonStyle(PressScaleStyle())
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

    // MARK: - Header (native nav bar: number · direction · star/close)

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        if #available(iOS 26, *) {
            ToolbarItem(placement: .topBarLeading) { leading }
                .sharedBackgroundVisibility(.hidden)
        } else {
            ToolbarItem(placement: .topBarLeading) { leading }
        }
        ToolbarItem(placement: .principal) { principal }
        // one unconditional group — a conditional ToolbarItem freezes sibling
        // toolbar updates on iOS 26 (the principal title stayed stuck on its
        // pre-bundle render, killing the direction menu).
        ToolbarItemGroup(placement: .topBarTrailing) {
            Button(action: onToggleFavorite) {
                Image(systemName: isFavorite ? "star.fill" : "star")
            }
            .tint(isFavorite ? .yellow : nil)
            .sensoryFeedback(.selection, trigger: isFavorite)
            .accessibilityLabel(isFavorite ? "Remove favourite" : "Add favourite")
            Button {
                closeFeedback.toggle()
                onClose()
            } label: {
                Image(systemName: "xmark")
            }
            .sensoryFeedback(.impact, trigger: closeFeedback)
            .accessibilityLabel("Close")
        }
    }

    private var leading: some View {
        LineNumber(shortName: selection.shortName, color: selection.color, size: 28)
            .fixedSize() // don't let the nav bar truncate 3-char lines (e.g. "102")
    }

    /// The direction headsign, with the live bus's ETA trailing.
    @ViewBuilder
    private var principal: some View {
        if showDirectionMenu {
            // tap the destination → a glass menu of both directions, current ticked
            Menu {
                Picker("Direction", selection: directionSelection) {
                    ForEach(allDirections, id: \.self) { dir in
                        // menu rows have room — show the full headsign untruncated
                        Text(headsign(dir)).tag(dir)
                    }
                }
            } label: {
                // fresh identity per direction: the title view is rebuilt at its
                // new size instead of resized in place (resizing clipped the edge
                // glyphs), and the label never outgrows the nav bar's available
                // width — an overflowing principal view stops receiving taps
                headsignLabel(for: displayDirection, interactive: true)
                    .id(displayDirection)
            }
            .sensoryFeedback(.selection, trigger: currentDirection)
        } else {
            headsignLabel(for: displayDirection, interactive: false)
        }
    }

    /// Max characters for the nav-bar direction title before tail-truncation —
    /// longer labels overlap the leading line badge (menu rows stay untruncated).
    private let headsignTitleLimit = 15

    /// Display-ready (truncated) headsign — resolved before it reaches any view.
    private func titleHeadsign(_ dir: Int) -> String {
        headsign(dir).truncated(to: headsignTitleLimit)
    }

    /// The "→ destination" title for a direction; gains a chevron when it doubles as
    /// the direction menu trigger. A live bus also shows its ETA to the terminal.
    private func headsignLabel(for dir: Int, interactive: Bool) -> some View {
        HStack(spacing: 6) {
            HStack(spacing: 5) {
                Image(systemName: "arrow.right.circle.fill")
                    .font(.footnote)
                Text(titleHeadsign(dir))
                    .font(.headline)
                    .lineLimit(1)
                    .accessibilityLabel(headsign(dir))
                if interactive {
                    Image(systemName: "chevron.down")
                        .font(.caption2.weight(.bold))
                }
            }
            .foregroundStyle(selection.color)
            if let eta = etaToDestination {
                Text("\(eta) min")
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
                    .contentTransition(.numericText(value: Double(eta)))
                    .animation(DS.Motion.snappy, value: eta)
            }
        }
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

    /// Push the stop's arrivals as a child. The map focus (centre + active pin)
    /// follows `selectedStop` via `onChange`.
    private func selectStop(_ stop: PlainStopWithTime) {
        selectedStop = stop
    }

    /// A bus in the stop's arrivals was tapped — pop back and move to that bus.
    /// Clearing `selectedStop` matters when the bus is on the same line (the
    /// sheet isn't re-presented, so it must pop back to route content here).
    private func selectArrival(_ arrival: StopArrival) {
        selectedStop = nil
        onSelectArrival(arrival)
    }

    /// Live bus → minutes from its nearest stop to the final stop, off the
    /// timetable offsets. Absent for a plain route (no live position).
    private var etaToDestination: Int? {
        guard isLiveBus,
              let coordinate = vehicle?.coordinate,
              let stops = directionStops[displayDirection],
              let nearest = stops.nearestIndex(to: coordinate),
              let base = Departure(stops[nearest].arrivalTime ?? "")?.minutesOfDay,
              let end = Departure(stops.last?.arrivalTime ?? "")?.minutesOfDay
        else { return nil }
        return max(end - base, 0)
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
        let hour = schedule
            .first { $0.serviceDay == ServiceDay.current.rawValue }?
            .departures(directionId: displayDirection)
            .first { $0.minutesOfDay >= Date().minutesOfDay }?
            .hour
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

    @ViewBuilder
    private func timetableSection(_ dir: Int) -> some View {
        if !schedule.isEmpty {
            TimetableView(
                schedule: schedule,
                directionId: dir,
                shortName: selection.shortName,
                routeType: selection.routeType,
                color: selection.color,
                day: $timetableDay,
                scrollMetrics: scrollMetrics
            )
            .id(timetableAnchor)
        }
    }

    /// Origin → destination strip with the swap control — direction's home on
    /// the page (the timetable below just follows it).
    @ViewBuilder
    private func directionSection(_ dir: Int) -> some View {
        if let endpoints = directionEndpoints(dir) {
            DirectionSection(
                origin: endpoints.origin,
                destination: endpoints.destination,
                color: selection.color,
                onSwap: swapDirection
            )
        }
    }

    /// Where this direction boards and terminates — the first/last stop of the
    /// displayed direction, so it always agrees with the stops rail below. The
    /// scraped timetable's terminal pair (direction 0 rides in→out, 1 out→in,
    /// matching `RouteScheduleSummary`) covers the gap before stops load.
    private func directionEndpoints(_ dir: Int) -> (origin: String, destination: String)? {
        if let stops = directionStops[dir], stops.count > 1,
           let first = stops.first?.stopName, let last = stops.last?.stopName
        {
            return (first, last)
        }
        guard let row = schedule.first, !row.inStopName.isEmpty, !row.outStopName.isEmpty else { return nil }
        return dir == 1
            ? (row.outStopName, row.inStopName)
            : (row.inStopName, row.outStopName)
    }

    /// The timetable swap button's action — same flip as the title menu; nil
    /// (button hidden) for a live bus or a single-direction route.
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
