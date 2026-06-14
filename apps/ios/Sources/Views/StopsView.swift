import CoreLocation
import SwiftUI

/// The line's stops timeline, shown inline in the route sheet. A live bus shows
/// only its remaining stops with ETAs; a plain route shows every stop with its
/// scheduled time. Each stop is tappable (chevron) → its own detail view, and
/// lists the other lines that serve it (collapsed to a few).
struct StopsTimeline: View {
    let color: Color
    let routeId: Int
    let stops: [PlainStopWithTime]
    let vehicle: Vehicle?
    let stopRoutes: [Int: [ConnectingRoute]]
    let onSelectRoute: (Int) -> Void
    let onSelectStop: (PlainStopWithTime) -> Void

    private var isLiveBus: Bool {
        vehicle != nil
    }

    var body: some View {
        let rows = renderedStops
        VStack(alignment: .leading, spacing: 0) {
            header(count: rows.count)
                .padding(.bottom, DS.Space.s)
            ForEach(Array(rows.enumerated()), id: \.element.stop.id) { position, item in
                StopTimelineRow(
                    stop: item.stop,
                    color: color,
                    isFirst: position == 0,
                    isLast: position == rows.count - 1,
                    trailing: trailing(forStopAt: item.index),
                    connections: connections(for: item.stop),
                    onSelectRoute: onSelectRoute,
                    onSelectStop: { onSelectStop(item.stop) }
                )
            }
        }
    }

    private func header(count: Int) -> some View {
        HStack {
            Text("Stops")
                .font(.title3.weight(.bold))
            Spacer()
            Text(isLiveBus ? "\(count) remaining" : "\(count)")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .fontDesign(.default)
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
        guard let coordinate = vehicle?.coordinate else { return nil }
        return stops.nearestIndex(to: coordinate)
    }

    /// Other lines serving a stop — the current line removed, tram/trolley before
    /// bus, then numeric-ish by name.
    private func connections(for stop: PlainStopWithTime) -> [ConnectingRoute] {
        (stopRoutes[stop.stopId] ?? [])
            .filter { $0.routeId != routeId }
            .sorted {
                $0.routeType != $1.routeType
                    ? $0.routeType < $1.routeType
                    : $0.routeShortName.localizedStandardCompare($1.routeShortName) == .orderedAscending
            }
    }

    /// Live bus → ETA from its nearest stop (relative offsets). Plain route → the
    /// scheduled clock time.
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
}

/// One stop on the Transit-style timeline: a bold continuous rail with a large
/// dot sitting on top of it (the line runs unbroken behind the dot, capping at
/// the first/last stop). The name + time + chevron is tappable → the stop's
/// detail; below it, tappable chips for the other lines serving this stop
/// (collapsed to a few with a "+N" expander).
struct StopTimelineRow: View {
    let stop: PlainStopWithTime
    let color: Color
    let isFirst: Bool
    let isLast: Bool
    let trailing: String
    let connections: [ConnectingRoute]
    let onSelectRoute: (Int) -> Void
    let onSelectStop: () -> Void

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
                Button(action: onSelectStop) {
                    HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                        // name + chevron sit together; the chevron hugs the name,
                        // not the far edge
                        HStack(alignment: .firstTextBaseline, spacing: 3) {
                            Text(stop.stopName)
                                .font(.headline)
                                .foregroundStyle(.primary)
                                .lineLimit(2)
                                .minimumScaleFactor(0.85)
                            Image(systemName: "chevron.right")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(.tertiary)
                        }
                        Spacer(minLength: DS.Space.s)
                        Text(trailing)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.secondary)
                            .monospacedDigit()
                    }
                }
                .buttonStyle(.plain)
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

/// Per-stop detail — pushed when tapping a stop. A placeholder for now (lists the
/// lines serving the stop); real departures/board info to be filled in later.
struct StopDetailView: View {
    let stop: PlainStopWithTime
    let color: Color
    let lines: [ConnectingRoute]
    let onSelectRoute: (Int) -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: DS.Space.l) {
                if !lines.isEmpty {
                    VStack(alignment: .leading, spacing: DS.Space.s) {
                        Text("Lines here")
                            .font(.headline)
                        FlowLayout(spacing: 6) {
                            ForEach(lines) { route in
                                ConnectingRouteChip(route: route) { onSelectRoute(route.routeId) }
                            }
                        }
                    }
                }
                Text("More stop details coming soon.")
                    .font(.subheadline)
                    .fontDesign(.default)
                    .foregroundStyle(.secondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding()
        }
        .scrollIndicators(.hidden)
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
