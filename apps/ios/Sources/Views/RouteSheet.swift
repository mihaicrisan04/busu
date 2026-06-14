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
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    let onClose: () -> Void

    @State private var closeFeedback = false
    @State private var headerHeight: CGFloat = 0

    /// How far *below* the header the fog keeps fading. The gradient starts at the
    /// very top (top of the header) and runs gradually over `headerHeight +
    /// fogReach`, so the fade is soft across plenty of vertical space.
    private let fogReach: CGFloat = 96

    private var isLiveBus: Bool {
        vehicle != nil
    }

    var body: some View {
        ScrollView {
            VStack(spacing: DS.Space.l) {
                nextDepartures
                stopsSection
                timetableSection
            }
            .padding(.horizontal)
            .padding(.top, DS.Space.l) // start the cards a touch lower on first paint
            .padding(.bottom, DS.Space.xl)
        }
        // content dissolves into "fog" (lowering opacity) as it rises toward the
        // floating header, instead of a hard cut at the container edge
        .mask(scrollMask)
        .safeAreaInset(edge: .top, spacing: 0) {
            headerRow
                .padding(.horizontal, DS.Space.l)
                .padding(.vertical, DS.Space.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { headerHeight = $0 }
        }
        .background(Color(.systemGroupedBackground))
    }

    // MARK: - Header (floating, no bar — the fog does the separation)

    private var scrollMask: some View {
        VStack(spacing: 0) {
            // one long, gradual fog starting at the very top (top of the header)
            LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)
                .frame(height: headerHeight + fogReach)
            Color.black
        }
        .ignoresSafeArea()
    }

    private var headerRow: some View {
        HStack(alignment: .center, spacing: DS.Space.m) {
            LineNumber(shortName: selection.shortName, color: selection.color, size: 36)
                .frame(minWidth: 52, alignment: .leading)
            HStack(spacing: 5) {
                Image(systemName: "arrow.right.circle.fill")
                    .font(.footnote)
                Text(headsign)
                    .font(.headline)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .foregroundStyle(selection.color)
            Spacer()
            actions
        }
    }

    private var headsign: String {
        bundle?.activeTrip?.tripHeadsign
            ?? stops.last?.stopName
            ?? bundle?.route.routeLongName
            ?? route?.longName
            ?? selection.typeLabel
    }

    private var actions: some View {
        HStack(spacing: DS.Space.m) {
            Button(action: onToggleFavorite) {
                Image(systemName: isFavorite ? "star.fill" : "star")
                    .font(.title2)
                    .foregroundStyle(isFavorite ? .yellow : .gray)
            }
            .sensoryFeedback(.selection, trigger: isFavorite)
            Button {
                closeFeedback.toggle()
                onClose()
            } label: {
                Image(systemName: "xmark.circle.fill")
                    .font(.system(size: 30))
                    .symbolRenderingMode(.hierarchical)
                    .foregroundStyle(.gray)
            }
            .sensoryFeedback(.impact, trigger: closeFeedback)
            .accessibilityLabel("Close")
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

    @ViewBuilder
    private var stopsSection: some View {
        if !stops.isEmpty {
            let rows = renderedStops
            section {
                VStack(alignment: .leading, spacing: 0) {
                    HStack {
                        Text("Stops")
                            .font(.headline)
                        Spacer()
                        Text(isLiveBus ? "\(rows.count) remaining" : "\(rows.count)")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .fontDesign(.default)
                    }
                    .padding(.bottom, DS.Space.s)
                    ForEach(Array(rows.enumerated()), id: \.element.stop.id) { position, item in
                        StopTimelineRow(
                            stop: item.stop,
                            lineShort: selection.shortName,
                            color: selection.color,
                            isFirst: position == 0,
                            isLast: position == rows.count - 1,
                            trailing: trailing(forStopAt: item.index)
                        )
                    }
                }
            }
        } else if isLoading {
            section {
                HStack {
                    Text("Stops").font(.headline)
                    Spacer()
                    ProgressView()
                }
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

/// One stop on the Transit-style timeline: thick rounded rail + white dot, bold
/// name with a line chip, ETA/time trailing.
struct StopTimelineRow: View {
    let stop: PlainStopWithTime
    let lineShort: String
    let color: Color
    let isFirst: Bool
    let isLast: Bool
    let trailing: String

    var body: some View {
        HStack(alignment: .center, spacing: DS.Space.card) {
            rail
            VStack(alignment: .leading, spacing: 5) {
                Text(stop.stopName)
                    .font(.headline)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
                HStack(spacing: 5) {
                    Image(systemName: "bus.fill")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    LineChip(shortName: lineShort, color: color)
                }
            }
            Spacer(minLength: DS.Space.s)
            Text(trailing)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.secondary)
                .monospacedDigit()
        }
        .padding(.vertical, DS.Space.s)
    }

    private var rail: some View {
        VStack(spacing: 0) {
            Rectangle()
                .fill(isFirst ? Color.clear : color)
                .frame(width: 9)
            Circle()
                .fill(.white)
                .frame(width: 11, height: 11)
                .shadow(color: .black.opacity(0.15), radius: 1, y: 0.5)
            Rectangle()
                .fill(isLast ? Color.clear : color)
                .frame(width: 9)
        }
        .frame(width: 11)
        .frame(maxHeight: .infinity)
    }
}
