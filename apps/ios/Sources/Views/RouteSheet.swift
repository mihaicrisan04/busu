import CoreLocation
import SwiftUI

/// Shared detail sheet for a line — presented from the map (bus tap) and from the
/// schedules tab (route tap). Leads with the next scheduled departures, then the
/// stops timeline (remaining + ETA for a live bus, all stops for a plain route),
/// then the full timetable.
struct RouteSheet: View {
    let selection: RouteSelection
    let route: LocalRoute?
    let bundle: RouteBundle?
    let vehicle: Vehicle?
    let stops: [PlainStopWithTime]
    let stopRoutes: [Int: [ConnectingRoute]]
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    let onClose: () -> Void
    let onFlipDirection: () -> Void
    let onSelectRoute: (Int) -> Void

    @State private var closeFeedback = false

    private var isLiveBus: Bool {
        vehicle != nil
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: DS.Space.l) {
                    directionToggle
                    nextDepartures
                    stopsSection
                    timetableSection
                }
                .padding(.horizontal)
                .padding(.top, DS.Space.s)
                .padding(.bottom, DS.Space.xl)
            }
            .background(Color(.systemGroupedBackground))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { toolbar }
        }
    }

    // MARK: - Header (native nav bar: number · direction · close)

    @ToolbarContentBuilder
    private var toolbar: some ToolbarContent {
        // the line number, with no glass background (iOS 26 adds one by default)
        if #available(iOS 26, *) {
            ToolbarItem(placement: .topBarLeading) { numberLabel }
                .sharedBackgroundVisibility(.hidden)
        } else {
            ToolbarItem(placement: .topBarLeading) { numberLabel }
        }
        ToolbarItem(placement: .principal) {
            HStack(spacing: 5) {
                Image(systemName: "arrow.right.circle.fill")
                    .font(.footnote)
                Text(headsign)
                    .font(.headline)
                    .lineLimit(1)
            }
            .foregroundStyle(selection.color)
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

    private var numberLabel: some View {
        LineNumber(shortName: selection.shortName, color: selection.color, size: 28)
            .fixedSize() // don't let the nav bar truncate 3-char lines (e.g. "102")
    }

    private var headsign: String {
        bundle?.activeTrip?.tripHeadsign
            ?? stops.last?.stopName
            ?? bundle?.route.routeLongName
            ?? route?.longName
            ?? selection.typeLabel
    }

    /// The other direction's destination — only when there's no specific bus
    /// (i.e. arrived from search) and the line actually has two directions.
    private var otherHeadsign: String? {
        guard !isLiveBus, let trips = bundle?.trips, trips.count > 1,
              let current = bundle?.activeTrip?.directionId else { return nil }
        return trips.first { $0.directionId != current }?.tripHeadsign
    }

    @ViewBuilder
    private var directionToggle: some View {
        if let other = otherHeadsign {
            Button(action: onFlipDirection) {
                HStack(spacing: 6) {
                    Image(systemName: "arrow.left.arrow.right")
                        .font(.footnote.weight(.bold))
                    Text("To \(other)")
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)
                    Spacer(minLength: 0)
                }
                .foregroundStyle(selection.color)
                .padding(.horizontal, DS.Space.card)
                .padding(.vertical, DS.Space.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
                .litCard(cornerRadius: DS.Radii.card)
            }
            .buttonStyle(.plain)
            .sensoryFeedback(.selection, trigger: directionId)
        }
    }

    // MARK: - Next departures (hero)

    @ViewBuilder
    private var nextDepartures: some View {
        let departures = directionDepartures
        if !departures.isEmpty {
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

    private var directionId: Int {
        bundle?.activeTrip?.directionId ?? 0
    }

    /// Today's departures for the active direction (CTP timetable).
    private var directionDepartures: [Departure] {
        schedule
            .first { $0.serviceDay == ServiceDay.current.rawValue }?
            .departures(directionId: directionId) ?? []
    }

    // MARK: - Stops

    /// Stops live directly on the sheet (not in a card) so the continuous rail can
    /// run unbroken down the whole timeline.
    @ViewBuilder
    private var stopsSection: some View {
        if !stops.isEmpty {
            let rows = renderedStops
            VStack(alignment: .leading, spacing: 0) {
                stopsHeader(count: rows.count)
                    .padding(.bottom, DS.Space.s)
                ForEach(Array(rows.enumerated()), id: \.element.stop.id) { position, item in
                    StopTimelineRow(
                        stop: item.stop,
                        color: selection.color,
                        isFirst: position == 0,
                        isLast: position == rows.count - 1,
                        trailing: trailing(forStopAt: item.index),
                        connections: connections(for: item.stop),
                        onSelectRoute: onSelectRoute
                    )
                }
            }
        } else if isLoading {
            HStack {
                stopsHeader(count: nil)
                Spacer()
                ProgressView()
            }
        }
    }

    private func stopsHeader(count: Int?) -> some View {
        HStack {
            Text("Stops")
                .font(.title3.weight(.bold))
            Spacer()
            if let count {
                Text(isLiveBus ? "\(count) remaining" : "\(count)")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .fontDesign(.default)
            }
        }
    }

    /// All stops, or — for a live bus — only those from its nearest stop onward.
    private var renderedStops: [(index: Int, stop: PlainStopWithTime)] {
        let all = stops.enumerated().map { (index: $0.offset, stop: $0.element) }
        if isLiveBus, let nearest = nearestStopIndex {
            return Array(all[nearest...])
        }
        return all
    }

    private var nearestStopIndex: Int? {
        guard let coordinate = vehicle?.coordinate, !stops.isEmpty else { return nil }
        var best = 0
        var bestDistance = Double.greatestFiniteMagnitude
        for (i, stop) in stops.enumerated() {
            let dLat = stop.stopLat - coordinate.latitude
            let dLon = stop.stopLon - coordinate.longitude
            let d = dLat * dLat + dLon * dLon
            if d < bestDistance {
                bestDistance = d
                best = i
            }
        }
        return best
    }

    /// Other lines serving a stop — the current line removed (it's redundant on
    /// its own stops), tram/trolley before bus, then numeric-ish by name.
    private func connections(for stop: PlainStopWithTime) -> [ConnectingRoute] {
        (stopRoutes[stop.stopId] ?? [])
            .filter { $0.routeId != selection.routeId }
            .sorted {
                $0.routeType != $1.routeType
                    ? $0.routeType < $1.routeType
                    : $0.routeShortName.localizedStandardCompare($1.routeShortName) == .orderedAscending
            }
    }

    /// Live bus → ETA from its nearest stop (relative offsets, so correct
    /// regardless of the trip's absolute schedule time). Plain route → clock time.
    private func trailing(forStopAt index: Int) -> String {
        if isLiveBus, let nearest = nearestStopIndex,
           let base = minutesOfDay(stops[nearest].arrivalTime),
           let target = minutesOfDay(stops[index].arrivalTime) {
            let eta = max(target - base, 0)
            return eta == 0 ? "now" : "\(eta) min"
        }
        return clock(stops[index].arrivalTime)
    }

    private func minutesOfDay(_ time: String?) -> Int? {
        guard let time, let departure = Departure(time) else { return nil }
        return departure.minutesOfDay
    }

    private func clock(_ time: String?) -> String {
        guard let time, let departure = Departure(time) else { return "" }
        return departure.text
    }

    // MARK: - Timetable

    @ViewBuilder
    private var timetableSection: some View {
        if !schedule.isEmpty {
            section {
                TimetableView(schedule: schedule, directionId: directionId, color: selection.color)
            }
        }
    }

    // MARK: - Section container (lit card)

    private func section(@ViewBuilder _ content: () -> some View) -> some View {
        content()
            .padding(DS.Space.card)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
    }
}

/// One stop on the Transit-style timeline: a bold continuous rail with a large
/// dot sitting on top of it (the line runs unbroken behind the dot, capping at
/// the first/last stop), the stop name with ETA/time trailing, and — below —
/// tappable chips for the other lines serving this stop, collapsed to a few with
/// a "+N" expander when there are many.
struct StopTimelineRow: View {
    let stop: PlainStopWithTime
    let color: Color
    let isFirst: Bool
    let isLast: Bool
    let trailing: String
    let connections: [ConnectingRoute]
    let onSelectRoute: (Int) -> Void

    @State private var expanded = false

    /// how many connecting chips to show before collapsing behind a "+N"
    private let collapsedCount = 4
    // dot center sits this far below the row top, aligning it with the name line
    private let dotCenterY: CGFloat = 12
    private let dotSize: CGFloat = 22
    private let lineWidth: CGFloat = 8

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.card) {
            rail
            VStack(alignment: .leading, spacing: DS.Space.s) {
                HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                    Text(stop.stopName)
                        .font(.headline)
                        .lineLimit(2)
                        .minimumScaleFactor(0.85)
                    Spacer(minLength: DS.Space.s)
                    Text(trailing)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .monospacedDigit()
                }
                connectionChips
            }
            .padding(.bottom, DS.Space.m)
        }
        .frame(minHeight: 46, alignment: .top)
    }

    @ViewBuilder
    private var connectionChips: some View {
        if !connections.isEmpty {
            let shown = expanded ? connections : Array(connections.prefix(collapsedCount))
            let overflow = connections.count - shown.count
            FlowLayout(spacing: 6) {
                ForEach(shown) { route in
                    ConnectingRouteChip(route: route) { onSelectRoute(route.routeId) }
                }
                if overflow > 0 || expanded {
                    MoreChip(label: expanded ? "less" : "+\(overflow)") {
                        withAnimation(.snappy) { expanded.toggle() }
                    }
                }
            }
        }
    }

    private var rail: some View {
        // one continuous bold line with the dot overlaid on top, so the line reads
        // as unbroken behind the dot. Above-dot is clear on the first stop and
        // below-dot clear on the last, so the timeline caps at its ends.
        ZStack(alignment: .top) {
            VStack(spacing: 0) {
                Rectangle()
                    .fill(isFirst ? Color.clear : color)
                    .frame(width: lineWidth, height: dotCenterY)
                Rectangle()
                    .fill(isLast ? Color.clear : color)
                    .frame(width: lineWidth)
                    .frame(maxHeight: .infinity)
            }
            Circle()
                .fill(.white)
                .overlay(Circle().strokeBorder(color, lineWidth: 4))
                .frame(width: dotSize, height: dotSize)
                .shadow(color: .black.opacity(0.18), radius: 1.5, y: 0.5)
                .offset(y: dotCenterY - dotSize / 2)
        }
        .frame(width: dotSize)
    }
}

/// The "+N" / "less" expander chip for a stop's overflowing connecting lines.
struct MoreChip: View {
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .font(.caption.weight(.heavy))
                .foregroundStyle(.secondary)
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
                .background(.gray.opacity(0.16), in: .capsule)
                .overlay(Capsule().strokeBorder(.gray.opacity(0.25), lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label == "less" ? "Show fewer lines" : "Show more lines")
    }
}

/// A small tappable chip for a line serving a stop — its number in the line's
/// colour on a soft tinted card, à la the Transit connections row.
struct ConnectingRouteChip: View {
    let route: ConnectingRoute
    let action: () -> Void

    @State private var tapped = false

    var body: some View {
        Button {
            tapped.toggle()
            action()
        } label: {
            Text(route.routeShortName)
                .font(.caption.weight(.heavy))
                .foregroundStyle(route.color)
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
                .background(route.color.opacity(0.14), in: .capsule)
                .overlay(Capsule().strokeBorder(route.color.opacity(0.28), lineWidth: 1))
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.selection, trigger: tapped)
        .accessibilityLabel("Line \(route.routeShortName)")
    }
}
