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

    /// The stops showing every connecting line, by stop id. Kept here: a
    /// row is only built while it's near the screen.
    @State private var expanded: Set<String> = []

    private var isLiveBus: Bool {
        vehicle != nil
    }

    var body: some View {
        let _: Void = RenderProbe.hit("StopsTimeline")
        let nearest = nearestStopIndex
        let rows = renderedStops(from: nearest)
        let base = nearest.flatMap { serviceMinute(stops[$0].arrivalTime) }
        // lazy: a line opens with its stops below the fold, and laying out
        // every row and its chips up front dropped frames as the sheet rose
        LazyVStack(alignment: .leading, spacing: 0) {
            header(count: rows.count)
                .padding(.bottom, DS.Space.s)
            ForEach(Array(rows.enumerated()), id: \.element.stop.id) { position, item in
                StopTimelineRow(
                    stop: item.stop,
                    color: color,
                    isFirst: position == 0,
                    isLast: position == rows.count - 1,
                    trailing: trailing(forStopAt: item.index, liveBase: base),
                    connections: connections(for: item.stop),
                    expanded: expanded.contains(item.stop.id),
                    onToggleExpanded: {
                        withAnimation(.snappy) { expanded.formSymmetricDifference([item.stop.id]) }
                    },
                    onSelectRoute: onSelectRoute,
                    onSelectStop: { onSelectStop(item.stop) }
                )
            }
        }
    }

    private func header(count: Int) -> some View {
        HStack {
            Text("Stops")
                .dsSectionTitle()
            Spacer()
            Text(isLiveBus ? "\(count) remaining" : "\(count)")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .fontDesign(.default)
        }
    }

    /// All stops, or — for a live bus — only those from its nearest stop onward.
    private func renderedStops(from nearest: Int?) -> [(index: Int, stop: PlainStopWithTime)] {
        let all = stops.enumerated().map { (index: $0.offset, stop: $0.element) }
        if let nearest {
            return Array(all[nearest...])
        }
        return all
    }

    /// Nil for a plain route.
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

    /// Live bus → ETA from its nearest stop's time, `liveBase` (relative
    /// offsets). Plain route → the scheduled clock time.
    private func trailing(forStopAt index: Int, liveBase: Int?) -> String {
        if let base = liveBase, let target = serviceMinute(stops[index].arrivalTime) {
            return max(target - base, 0).shortMinutes
        }
        return clock(stops[index].arrivalTime)
    }

    private func serviceMinute(_ time: String?) -> Int? {
        guard let time, let departure = Departure(time) else { return nil }
        return departure.serviceMinute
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
    let expanded: Bool
    let onToggleExpanded: () -> Void
    let onSelectRoute: (Int) -> Void
    let onSelectStop: () -> Void

    /// how many connecting chips to show before collapsing behind a "+N"
    private let collapsedCount = 4
    // dot center sits this far below the row top, aligning it with the name line
    static let dotCenterY: CGFloat = 12
    static let dotSize: CGFloat = 22
    static let lineWidth: CGFloat = 8
    static let minHeight: CGFloat = 46

    var body: some View {
        let _: Void = RenderProbe.hit("StopTimelineRow")
        // the content alone sets the row's height and the rail fills it from
        // behind: a stretchy rail beside it left expanded chips short of room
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
        .padding(.leading, Self.dotSize + DS.Space.card)
        .frame(maxWidth: .infinity, minHeight: Self.minHeight, alignment: .topLeading)
        .background(alignment: .topLeading) { rail }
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
                    MoreChip(expanded: expanded, overflow: overflow, action: onToggleExpanded)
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
                    .frame(width: Self.lineWidth, height: Self.dotCenterY)
                Rectangle()
                    .fill(isLast ? Color.clear : color)
                    .frame(width: Self.lineWidth)
                    .frame(maxHeight: .infinity)
            }
            Circle()
                .fill(.white)
                .overlay(Circle().strokeBorder(color, lineWidth: 4))
                .frame(width: Self.dotSize, height: Self.dotSize)
                .shadow(color: .black.opacity(0.18), radius: 1.5, y: 0.5)
                .offset(y: Self.dotCenterY - Self.dotSize / 2)
        }
        .frame(width: Self.dotSize)
    }
}

/// A small tappable chip for a line serving a stop.
struct ConnectingRouteChip: View {
    let route: ConnectingRoute
    let action: () -> Void

    @State private var tapped = false

    var body: some View {
        Button {
            tapped.toggle()
            action()
        } label: {
            ConnectingRouteLabel(route: route)
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.selection, trigger: tapped)
    }
}

/// A line serving a stop: its number in the line's colour on a soft tinted
/// card, à la the Transit connections row. `ConnectingRouteChip` taps it;
/// station search rows, where the whole row is the button, show it as is.
struct ConnectingRouteLabel: View {
    let route: ConnectingRoute

    var body: some View {
        Text(route.routeShortName)
            .font(.caption.weight(.heavy))
            .foregroundStyle(route.color)
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(route.color.opacity(0.14), in: .capsule)
            .overlay(Capsule().strokeBorder(route.color.opacity(0.28), lineWidth: 1))
            .accessibilityLabel("Line \(route.routeShortName)")
    }
}

/// The "+N" / "less" expander chip for a stop's overflowing connecting lines.
struct MoreChip: View {
    let expanded: Bool
    let overflow: Int
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(expanded ? String(localized: "less") : "+\(overflow)")
                .font(.caption.weight(.heavy))
                .foregroundStyle(.secondary)
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
                .background(.gray.opacity(0.16), in: .capsule)
                .overlay(Capsule().strokeBorder(.gray.opacity(0.25), lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(expanded ? "Show fewer lines" : "Show more lines")
    }
}
