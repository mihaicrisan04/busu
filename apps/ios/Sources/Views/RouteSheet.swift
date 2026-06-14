import CoreLocation
import SwiftUI

/// Shared detail sheet for a line — presented from the map (bus tap) and from the
/// schedules tab (route tap). Shows one direction at a time; a route view gets a
/// glass toggle to flip directions (both are preloaded, so it's instant). Tapping
/// a stop replaces the sheet content with that stop's detail in place (and selects
/// it on the map).
struct RouteSheet: View {
    let selection: RouteSelection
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

    @State private var closeFeedback = false
    @State private var selectedStop: PlainStopWithTime?
    @State private var currentDirection: Int

    init(
        selection: RouteSelection,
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
        onSelectRoute: @escaping (Int) -> Void,
        onFocusStop: @escaping (PlainStopWithTime?) -> Void,
        onSelectArrival: @escaping (StopArrival) -> Void,
        onDirectionChange: @escaping (Int) -> Void,
        initialDirection: Int
    ) {
        self.selection = selection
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
                if let stop = selectedStop {
                    StopArrivalsView(stopId: stop.stopId, onSelect: selectArrival)
                        .transition(.opacity)
                } else {
                    routeContent
                        .id(displayDirection) // crossfade the whole view on a direction change
                        .transition(.opacity)
                }
            }
            // animate only the content crossfade — scoping it here keeps the nav
            // bar title swapping cleanly instead of zooming in from offscreen
            .animation(.easeInOut(duration: 0.25), value: selectedStop)
            .animation(.easeInOut(duration: 0.25), value: displayDirection)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
            // map focus + active pin follow the viewed stop (and clear on back)
            .onChange(of: selectedStop) { _, stop in onFocusStop(stop) }
        }
    }

    private var routeContent: some View {
        ScrollView {
            VStack(spacing: DS.Space.l) {
                directionToggle
                nextDeparturesSection(displayDirection)
                stopsSection(displayDirection)
                timetableSection(displayDirection)
                lastUpdatedFooter
            }
            .padding(.horizontal)
            .padding(.top, DS.Space.s)
            .padding(.bottom, DS.Space.xl)
        }
    }

    // MARK: - Direction toggle (glass) — route view with two directions

    @ViewBuilder
    private var directionToggle: some View {
        if !isLiveBus, let other = otherDirection {
            Button {
                currentDirection = other
                onDirectionChange(other)
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "arrow.left.arrow.right")
                        .font(.footnote.weight(.bold))
                    Text("To \(headsign(other))")
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)
                    Spacer(minLength: 0)
                }
                .foregroundStyle(selection.color)
                .padding(.horizontal, DS.Space.card)
                .padding(.vertical, DS.Space.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .glassToggle(cornerRadius: DS.Radii.card)
            }
            .buttonStyle(.plain)
            .sensoryFeedback(.selection, trigger: currentDirection)
        }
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

    // MARK: - Header (native nav bar: number/back · direction/stop · close)

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        if #available(iOS 26, *) {
            ToolbarItem(placement: .topBarLeading) { leading }
                .sharedBackgroundVisibility(.hidden)
        } else {
            ToolbarItem(placement: .topBarLeading) { leading }
        }
        ToolbarItem(placement: .principal) { principal }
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

    /// The line number, or a back chevron while viewing a stop.
    @ViewBuilder
    private var leading: some View {
        if selectedStop != nil {
            Button {
                selectedStop = nil
            } label: {
                Image(systemName: "chevron.left")
            }
            .accessibilityLabel("Back to line")
        } else {
            LineNumber(shortName: selection.shortName, color: selection.color, size: 28)
                .fixedSize() // don't let the nav bar truncate 3-char lines (e.g. "102")
        }
    }

    /// The stop name while viewing a stop, otherwise the direction headsign with
    /// the live bus's ETA trailing.
    @ViewBuilder
    private var principal: some View {
        if let stop = selectedStop {
            Text(stop.stopName)
                .font(.headline)
                .lineLimit(1)
        } else {
            HStack(spacing: 6) {
                HStack(spacing: 5) {
                    Image(systemName: "arrow.right.circle.fill")
                        .font(.footnote)
                    Text(headsign(displayDirection))
                        .font(.headline)
                        .lineLimit(1)
                }
                .foregroundStyle(selection.color)
                if let eta = etaToDestination {
                    Text("\(eta) min")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.secondary)
                        .monospacedDigit()
                }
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

    // MARK: - Next departures (hero — route view only; a live bus has departed)

    @ViewBuilder
    private func nextDeparturesSection(_ dir: Int) -> some View {
        if !isLiveBus {
            let departures = directionDepartures(dir)
            if !departures.isEmpty {
                VStack(alignment: .leading, spacing: DS.Space.s) {
                    departsFromHeader(dir)
                    departureCards(departures)
                }
            }
        }
    }

    /// "Departs from {origin}" — the origin terminal in a bolder, larger run.
    @ViewBuilder
    private func departsFromHeader(_ dir: Int) -> some View {
        if let origin = directionStops[dir]?.first?.stopName {
            (
                Text("Departs from ")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    + Text(origin)
                    .font(.headline)
                    .foregroundStyle(.primary)
            )
            .lineLimit(1)
            .minimumScaleFactor(0.85)
        }
    }

    private func departureCards(_ departures: [Departure]) -> some View {
        TimelineView(.everyMinute) { context in
            let now = context.date.minutesOfDay
            let upcoming = Array(departures.filter { $0.minutesOfDay >= now }.prefix(3))
            HStack(spacing: DS.Space.m) {
                if upcoming.isEmpty {
                    departureCard(minutes: nil, highlighted: true)
                } else {
                    ForEach(Array(upcoming.enumerated()), id: \.element.id) { index, dep in
                        departureCard(minutes: dep.minutesOfDay - now, highlighted: index == 0)
                    }
                }
            }
        }
    }

    private func departureCard(minutes: Int?, highlighted: Bool) -> some View {
        VStack(spacing: 2) {
            Text(minutes.map(String.init) ?? "—")
                .font(.system(size: 32, weight: .heavy, design: .rounded))
                .monospacedDigit()
            Text(minutes == 1 ? "minute" : "minutes")
                .font(.caption.weight(.semibold))
            Text(minutes == nil ? "NONE TODAY" : "SCHEDULED")
                .font(.system(size: 9, weight: .heavy))
                .tracking(0.5)
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(.white.opacity(0.22), in: .capsule)
                .padding(.top, 3)
        }
        .foregroundStyle(.white)
        .frame(maxWidth: .infinity)
        .padding(.vertical, DS.Space.card)
        .background(
            (highlighted ? selection.color : selection.color.opacity(0.55)).gradient,
            in: .rect(cornerRadius: DS.Radii.card)
        )
        .litCard(cornerRadius: DS.Radii.card)
    }

    /// Today's departures for a direction (CTP timetable).
    private func directionDepartures(_ dir: Int) -> [Departure] {
        schedule
            .first { $0.serviceDay == ServiceDay.current.rawValue }?
            .departures(directionId: dir) ?? []
    }

    // MARK: - Stops

    @ViewBuilder
    private func stopsSection(_ dir: Int) -> some View {
        let stops = directionStops[dir] ?? []
        if !stops.isEmpty {
            StopsTimeline(
                color: selection.color,
                routeId: selection.routeId,
                stops: stops,
                vehicle: vehicle,
                stopRoutes: stopRoutes,
                onSelectRoute: onSelectRoute,
                onSelectStop: selectStop
            )
        } else if isLoading {
            HStack {
                Text("Stops").font(.title3.weight(.bold))
                Spacer()
                ProgressView()
            }
        }
    }

    /// Replace the sheet content with the stop's arrivals (in place). The map
    /// focus (centre + active pin) follows `selectedStop` via `onChange`.
    private func selectStop(_ stop: PlainStopWithTime) {
        selectedStop = stop
    }

    /// A bus in the stop's arrivals was tapped — leave the stop view and move to
    /// that bus. Clearing `selectedStop` matters when the bus is on the same line
    /// (the sheet isn't re-presented, so it must swap back to route content here).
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

    @ViewBuilder
    private func timetableSection(_ dir: Int) -> some View {
        if !schedule.isEmpty {
            TimetableView(schedule: schedule, directionId: dir, color: selection.color)
        }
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

private extension View {
    /// Glass surface for the direction toggle — Liquid Glass on iOS 26, a material
    /// capsule-ish card below it.
    @ViewBuilder
    func glassToggle(cornerRadius: CGFloat) -> some View {
        if #available(iOS 26, *) {
            glassEffect(.regular.interactive(), in: .rect(cornerRadius: cornerRadius))
        } else {
            background(.ultraThinMaterial, in: .rect(cornerRadius: cornerRadius))
                .overlay(
                    RoundedRectangle(cornerRadius: cornerRadius)
                        .strokeBorder(.primary.opacity(0.08))
                )
        }
    }
}
