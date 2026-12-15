import CoreLocation
import SwiftUI
import TipKit

/// The route sheet's peek and how far the sheet has risen off it, as the
/// bottom fade's 0…1 progress. Observable on purpose: only the fade and the
/// header read it, so neither a drag nor a measurement re-renders the sheet.
/// `isCompact` flips once, when the sheet is too short for its full header.
/// A drag reports the height every frame and the progress follows it as is;
/// a release reports one jump to the detent, and that step is animated.
@MainActor @Observable
final class SheetRise {
    /// What the peek is made of, as the sheet measured it.
    struct PeekParts: Equatable {
        var showsTickets = true
        var header: CGFloat = 0
        var tickets: CGFloat = 0
        var bottomInset: CGFloat = 0
    }

    private(set) var fade: Double = 1
    private(set) var isCompact = false
    @ObservationIgnored private var lastHeight: CGFloat = .infinity
    /// A height change bigger than a drag frame can produce: a snap.
    private static let jump: CGFloat = 24

    @ObservationIgnored private var peek: CGFloat = 0
    /// The first height comes from a sizing pass, header-high, not from where
    /// the sheet rests. Nothing follows the height until a turn later, when
    /// the sheet has its real size: a pill header for one pass would cost the
    /// opening frame two more.
    @ObservationIgnored private var isSized = false
    @ObservationIgnored private var report: Task<Void, Never>?
    /// Only the screen on top speaks for the sheet's peek.
    @ObservationIgnored private var isShown = false

    @ObservationIgnored var parts = PeekParts() {
        didSet {
            if parts != oldValue {
                measurePeek()
            }
        }
    }

    @ObservationIgnored var height: CGFloat = .infinity {
        didSet {
            if oldValue == .infinity {
                Task { [weak self] in
                    self?.isSized = true
                    // a sheet opening on its pill shows it at once, not morphing into it
                    var settle = Transaction()
                    settle.disablesAnimations = true
                    withTransaction(settle) { self?.update() }
                }
            }
            update()
        }
    }

    @ObservationIgnored private let fadeRise: ClosedRange<CGFloat>
    @ObservationIgnored private let compactBelow: CGFloat
    @ObservationIgnored private let onPeekChange: (CGFloat) -> Void

    /// `fade` is points risen above the peek; `compactBelow` is a sheet height.
    init(fade: ClosedRange<CGFloat>, compactBelow: CGFloat, onPeekChange: @escaping (CGFloat) -> Void) {
        fadeRise = fade
        self.compactBelow = compactBelow
        self.onPeekChange = onPeekChange
    }

    /// Back on top, this line's peek is the sheet's again.
    func show() {
        isShown = true
        reportPeek()
    }

    func hide() {
        isShown = false
        report?.cancel()
    }

    /// Hands the peek to the host once it has held for a moment: the title
    /// can re-wrap as the line loads, and the detent moves once it settles.
    private func reportPeek() {
        guard isShown, peek > 0 else { return }
        report?.cancel()
        report = Task { [peek, onPeekChange] in
            try? await Task.sleep(for: .milliseconds(150))
            if !Task.isCancelled {
                onPeekChange(peek)
            }
        }
    }

    private func measurePeek() {
        guard let measured = Self.peek(of: parts), measured != peek else { return }
        peek = measured
        update()
        reportPeek()
    }

    /// With the ticket tiles on, the peek shows the header and the tiles,
    /// ending one `DS.Space.l` under them: the inset the close button keeps
    /// from the top corner, so they sit concentric in the sheet. The sheet's
    /// bottom safe area counts towards it. Nil until measured. With the tiles
    /// off, the peek is the pill: just the compact header.
    private static func peek(of parts: PeekParts) -> CGFloat? {
        guard parts.showsTickets else { return SheetPill.detent }
        guard parts.header > 0, parts.tickets > 0 else { return nil }
        let content = parts.header + DS.Space.s + parts.tickets
        return max((content + DS.Space.l - parts.bottomInset).rounded(.up), SheetPill.steadyShapeMinHeight)
    }

    private func update() {
        guard isSized else {
            lastHeight = height
            return
        }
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
/// Equatable on what it shows (`Content`), so the map's side of a line
/// loading (its shape, the camera) never redraws it. The actions must only
/// reach what outlives a redraw (the view model, the stores), never a value
/// captured from one.
struct RouteSheet: View, Equatable {
    struct Content: Equatable {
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
        /// The ticket tiles lead the sheet (a setting).
        let showsTickets: Bool
        /// Which direction to open on (a Schedules row's current page).
        let initialDirection: Int

        @MainActor init(
            selection: RouteSelection,
            route: Route?,
            bundle: RouteBundle?,
            liveVehicleId: String?,
            directionStops: [Int: [PlainStopWithTime]],
            stopRoutes: [Int: [ConnectingRoute]],
            schedule: [PlainSchedule],
            isLoading: Bool,
            isFavorite: Bool,
            showsTickets: Bool,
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
            self.showsTickets = showsTickets
            self.initialDirection = initialDirection
        }
    }

    struct Actions {
        let onToggleFavorite: () -> Void
        /// Back to the screen this one was pushed from; nil when it's the first.
        let onBack: (() -> Void)?
        let onClose: () -> Void
        let onSelectRoute: (Int) -> Void
        let onSelectStop: (PlainStopWithTime) -> Void
        /// The sheet flipped direction — let the host re-highlight the map.
        let onDirectionChange: (Int) -> Void
        /// The peek this sheet needs (header, plus the ticket tiles when they're on).
        let onPeekHeightChange: (CGFloat) -> Void
        /// Minutes until the tapped bus reaches each stop ahead, by stop id.
        var busStopMinutes: () -> [Int: Int] = { [:] }
    }

    let content: Content
    let actions: Actions

    @State private var scrolled = false
    @State private var currentDirection: Int
    @State private var timetableDay: ServiceDay = .current
    /// Where each direction's timetable drum rests, by direction; a missing
    /// entry follows now. Only the timetable reads it.
    @State private var timetableAnchors: [Int: Int] = [:]
    /// Holds the measured peek too: measuring it never re-renders the sheet.
    @State private var rise: SheetRise
    @State private var bottomInset: CGFloat = 0

    init(content: Content, actions: Actions) {
        self.content = content
        self.actions = actions
        _currentDirection = State(initialValue: content.initialDirection)
        _rise = State(initialValue: SheetRise(
            fade: Self.fadeRise, compactBelow: SheetPill.steadyShapeMinHeight, onPeekChange: actions.onPeekHeightChange
        ))
    }

    nonisolated static func == (lhs: RouteSheet, rhs: RouteSheet) -> Bool {
        lhs.content == rhs.content && (lhs.actions.onBack == nil) == (rhs.actions.onBack == nil)
    }

    private var isLiveBus: Bool {
        content.liveVehicleId != nil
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
        .pinnedSheetHeader { header }
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { rise.height = $0 }
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: {
            bottomInset = $0
            rise.parts.bottomInset = $0
        }
        .animation(.easeInOut(duration: 0.25), value: displayDirection)
        .animation(DS.Motion.snappy, value: rise.isCompact)
        .onChange(of: isLiveBus, initial: true) { _, isLiveBus in AppTips.isBusSelected = isLiveBus }
        .onChange(of: content.showsTickets, initial: true) { _, shows in rise.parts.showsTickets = shows }
        .onAppear { rise.show() }
        .onDisappear {
            AppTips.isBusSelected = false
            rise.hide()
        }
    }

    private var routeContent: some View {
        ScrollView {
            VStack(spacing: DS.Space.l) {
                sections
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
            rise: rise, height: Self.bottomFade, overhang: bottomInset, liftsAtPeek: content.showsTickets
        ))
    }

    /// Tickets lead, then the timetable; the stops rail always sits last — riders
    /// reach for a ticket and a glance at the schedule, not the stop list.
    /// The timetable bleeds full width (its hairlines run edge to edge); the
    /// other sections keep the page's horizontal inset themselves.
    @ViewBuilder
    private var sections: some View {
        let dir = displayDirection
        if content.showsTickets {
            buyTicketsSection
                .padding(.horizontal)
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { rise.parts.tickets = $0 }
        }
        RouteDetails(isRoot: actions.onBack == nil) {
            TimetableView.placeholder(columns: timetableDirections.count)
        } content: {
            timetableSection(dir)
            // crossfades on a direction flip, overlapping rather than stacking
            ZStack(alignment: .top) {
                stopsSection(dir)
                    .id(dir)
                    .transition(.opacity)
            }
            .padding(.horizontal)
            lastUpdatedFooter
        }
    }

    // MARK: - Peek

    /// Height of the bottom dissolve, measured from the sheet's bottom edge.
    private static let bottomFade = StopArrivalsView.bottomFade
    /// The fade is in within the first few points of rise off the peek: what
    /// enters under the ticket tiles must already be dissolving, and a longer
    /// ramp let the next section flash lit before it dimmed.
    private static let fadeRise: ClosedRange<CGFloat> = 0 ... DS.Space.xs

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
                actions.onDirectionChange(newValue)
                AppTips.directionWasChanged()
            }
        )
    }

    /// The live bus's direction, resolved from the loaded bundle (falls back to the
    /// initial direction before it arrives).
    private var busDirection: Int {
        content.bundle?.activeTrip?.directionId ?? content.initialDirection
    }

    private var allDirections: [Int] {
        if let trips = content.bundle?.trips, !trips.isEmpty {
            return Array(Set(trips.map(\.directionId))).sorted()
        }
        return content.directionStops.keys.sorted()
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
                HeaderBackButton(action: actions.onBack)
                badge
            } title: {
                compactTitle
            } trailing: {
                HeaderCloseButton(action: actions.onClose)
            }
        } else {
            SheetHeader(scrolled: scrolled) {
                HeaderBackButton(action: actions.onBack)
                badge
            } title: {
                title
            } trailing: {
                HeaderCloseButton(action: actions.onClose)
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { rise.parts.header = $0 }
        }
    }

    private var badge: some View {
        LineNumber(shortName: content.selection.shortName, color: content.selection.color, size: 28)
            .fixedSize()
    }

    /// The route title doubles as the direction picker for a route view with a
    /// second direction; a live bus just states where it's headed.
    @ViewBuilder
    private var title: some View {
        if showDirectionMenu {
            directionMenu {
                // rebuilt per direction so the label lays out at its new size
                // instead of resizing in place, and fades in alone so the two titles
                // never overlap mid-flip
                routeTitle(displayDirection, interactive: true)
                    .id(displayDirection)
                    .transition(.asymmetric(insertion: .opacity, removal: .identity))
            }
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
            directionMenu {
                destinationText(displayDirection)
                    .foregroundStyle(content.selection.color)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        } else {
            destinationText(displayDirection)
                .foregroundStyle(content.selection.color)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    /// Picks the direction from either title. The open menu and its tick wear
    /// the line's colour, not accent blue.
    private func directionMenu(@ViewBuilder label: () -> some View) -> some View {
        Menu {
            Picker("Direction", selection: directionSelection) {
                ForEach(allDirections, id: \.self) { dir in
                    Text(headsign(dir)).tag(dir)
                }
            }
        } label: {
            label()
        }
        .tint(content.selection.color)
    }

    /// "to Destination", the joining word light; the headsign alone before
    /// the stops load.
    private func destinationText(_ dir: Int) -> Text {
        guard let endpoints = directionEndpoints(dir) else {
            return Text(headsign(dir))
        }
        if endpoints.origin == endpoints.destination {
            return loopText(endpoints.origin)
        }
        return Text("to").fontWeight(.regular) + Text(" ") + Text(endpoints.destination)
    }

    /// Font and scaling come from `SheetHeader`; the title takes the full width
    /// (and the whole row is the menu's tap target). Always two lines tall, so
    /// flipping direction or the stops loading never resizes the header; a
    /// one-line title sits centred in that height, on the line number's centre.
    private func routeTitle(_ dir: Int, interactive: Bool) -> some View {
        Text(verbatim: " ")
            .lineLimit(2, reservesSpace: true)
            .hidden()
            .frame(maxWidth: .infinity, alignment: .leading)
            .overlay(alignment: .leading) {
                HStack(spacing: DS.Space.xs) {
                    fittedRouteText(dir)
                        .foregroundStyle(content.selection.color)
                        .multilineTextAlignment(.leading)
                    if interactive {
                        Image(systemName: "chevron.down")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .contentShape(Rectangle())
    }

    /// The route text when it fits in two lines. Otherwise the destination
    /// keeps a line of its own and the origin gives way in the middle, so
    /// where the bus is headed is never cut.
    @ViewBuilder
    private func fittedRouteText(_ dir: Int) -> some View {
        if let endpoints = directionEndpoints(dir), endpoints.origin != endpoints.destination {
            ViewThatFits(in: .vertical) {
                routeText(dir)
                    .lineLimit(nil)
                    .fixedSize(horizontal: false, vertical: true)
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 0) {
                        Text(endpoints.origin)
                            .lineLimit(1)
                            .minimumScaleFactor(1)
                            .truncationMode(.middle)
                        (Text(verbatim: " ") + Text("to"))
                            .fontWeight(.regular)
                            .fixedSize()
                    }
                    Text(endpoints.destination)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
                .accessibilityElement(children: .combine)
            }
        } else {
            routeText(dir).lineLimit(2)
        }
    }

    /// "Origin to Destination" — the endpoints bold, the joining word light.
    /// The headsign alone before the stops load.
    private func routeText(_ dir: Int) -> Text {
        guard let endpoints = directionEndpoints(dir) else {
            return Text(headsign(dir))
        }
        if endpoints.origin == endpoints.destination {
            return loopText(endpoints.origin)
        }
        return Text(endpoints.origin)
            + Text(" ")
            + Text("to").fontWeight(.regular)
            + Text(" ")
            + Text(endpoints.destination)
    }

    /// A direction that ends where it starts.
    private func loopText(_ origin: String) -> Text {
        Text("Loop from").fontWeight(.regular) + Text(" ") + Text(origin)
    }

    private func headsign(_ dir: Int) -> String {
        content.bundle?.trips.first { $0.directionId == dir }?.tripHeadsign
            ?? content.directionStops[dir]?.last?.stopName
            ?? content.bundle?.route.routeLongName
            ?? content.route?.longName
            ?? content.selection.typeLabel
    }
}

// MARK: - Sections

extension RouteSheet {
    /// Hero ticket shortcuts — buying a ticket is the top job on this screen.
    private var buyTicketsSection: some View {
        BuyTicketsSection(
            shortName: content.selection.shortName,
            color: content.selection.color,
            routeType: content.selection.routeType
        )
    }

    private func stopsSection(_ dir: Int) -> some View {
        LiveBus(id: content.liveVehicleId) { vehicle in
            StopsSection(
                content: StopsSection.Content(
                    stops: content.directionStops[dir] ?? [],
                    isLoading: content.isLoading,
                    color: content.selection.color,
                    routeId: content.selection.routeId,
                    vehicle: vehicle,
                    stopMinutes: vehicle == nil ? [:] : actions.busStopMinutes(),
                    stopRoutes: content.stopRoutes
                ),
                onSelectRoute: actions.onSelectRoute,
                onSelectStop: actions.onSelectStop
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
            content.schedule.contains { !$0.departures(directionId: dir).isEmpty }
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
            schedule: content.schedule,
            isLoading: content.isLoading,
            directionId: dir,
            directions: timetableDirections,
            shortName: content.selection.shortName,
            color: content.selection.color,
            day: $timetableDay,
            anchors: $timetableAnchors,
            isFavorite: content.isFavorite,
            onToggleFavorite: actions.onToggleFavorite,
            onSelectDirection: { directionSelection.wrappedValue = $0 }
        )
    }

    /// Where this direction boards and terminates — the first/last stop of the
    /// displayed direction, named as titles show them (`routeTitleStop`), for
    /// the header and the timetable wheels. The
    /// scraped timetable's terminal pair (direction 0 rides in→out, 1 out→in,
    /// matching `RouteScheduleSummary`) covers the gap before stops load.
    private func directionEndpoints(_ dir: Int) -> (origin: String, destination: String)? {
        if let stops = content.directionStops[dir], stops.count > 1,
           let first = stops.first?.stopName, let last = stops.last?.stopName {
            return (first.routeTitleStop, last.routeTitleStop)
        }
        guard let row = content.schedule.first, !row.inStopName.isEmpty, !row.outStopName.isEmpty else { return nil }
        return dir == 1
            ? (row.outStopName.routeTitleStop, row.inStopName.routeTitleStop)
            : (row.inStopName.routeTitleStop, row.outStopName.routeTitleStop)
    }

    // MARK: - Last updated footer

    /// Freshness of the live data — the tapped vehicle's last GPS fix. Absent for
    /// a plain route view (no live position to age).
    private var lastUpdatedFooter: some View {
        LiveBus(id: content.liveVehicleId) { vehicle in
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

/// Keep the expensive rows out of the first sheet layout. Pushed lines
/// already have a sheet, and returning to a mounted line keeps its state.
private struct RouteDetails<Placeholder: View, Content: View>: View {
    let isRoot: Bool
    @ViewBuilder let placeholder: () -> Placeholder
    @ViewBuilder let content: () -> Content

    @State private var ready = false

    var body: some View {
        if ready || !isRoot {
            content()
        } else {
            placeholder()
                .task {
                    try? await Task.sleep(for: .milliseconds(90))
                    guard !Task.isCancelled else { return }
                    MapProbe.mark("Route details requested")
                    ready = true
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
        content(id.flatMap { id in repository.mapVehicles.first { $0.id == id } })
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

extension String {
    /// A stop as a route title names it: no arrival or departure suffix, no
    /// underscores or doubled spaces, and a short prefix ("P-ța", "M-") never
    /// ends a line.
    var routeTitleStop: String {
        replacingOccurrences(of: "_", with: " ")
            .trimmingCharacters(in: .whitespaces)
            .replacingOccurrences(of: #"\s+(Sosire|Plecare|Sos\.?|Pl\.?)$"#, with: "", options: .regularExpression)
            .replacingOccurrences(of: #"\s{2,}"#, with: " ", options: .regularExpression)
            .replacingOccurrences(of: #"(?<!\p{L})(\p{L}{1,3})-(?=\p{L})"#, with: "$1\u{2011}", options: .regularExpression)
    }
}
