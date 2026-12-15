import CoreLocation
import SwiftUI

/// The line's stops timeline, shown inline in the route sheet. A plain route
/// shows every stop with its scheduled time. A live bus sits on the rail
/// between the stops it left behind (greyed, folded after the first one) and
/// the ones ahead, which carry ETAs. Each stop is tappable → its own detail,
/// and lists the other lines that serve it (collapsed to a few).
struct StopsTimeline: View {
    let color: Color
    let routeId: Int
    let stops: [PlainStopWithTime]
    let vehicle: Vehicle?
    /// Minutes until `vehicle` reaches each stop ahead, by stop id.
    let stopMinutes: [Int: Int]
    let stopRoutes: [Int: [ConnectingRoute]]
    let onSelectRoute: (Int) -> Void
    let onSelectStop: (PlainStopWithTime) -> Void

    /// The stops showing every connecting line, by stop id. Kept here: a
    /// row is only built while it's near the screen.
    @State private var expanded: Set<String> = []
    /// The bus whose passed stops are unfolded.
    @State private var unfoldedBusId: String?
    /// Where which bus was at the last redraw, for `busProgress` to continue
    /// from. Kept when the bus drops out of the feed for a moment.
    @State private var settled: SettledBus?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let _: Void = RenderProbe.hit("StopsTimeline")
        let previous = settled.flatMap { $0.busId == vehicle?.id ? $0.progress : nil }
        let progress = vehicle.flatMap { stops.busProgress(at: $0.coordinate, previous: previous) }
        let placed = vehicle.flatMap { bus in progress.map { SettledBus(busId: bus.id, progress: $0) } }
        let base = progress.flatMap { serviceMinute(stops[$0.leg].arrivalTime) }
        // lazy: a line opens with its stops below the fold, and laying out
        // every row and its chips up front dropped frames as the sheet rose
        LazyVStack(alignment: .leading, spacing: 0) {
            header
                .padding(.bottom, DS.Space.s)
            ForEach(timelineItems(progress)) { item in
                switch item.kind {
                case let .stop(index, state, rail):
                    // a stop the bus leaves shows again among the passed ones,
                    // in the same place: a fade here would ghost over that one
                    stopRow(index: index, state: state, rail: rail, liveBase: base)
                        .transition(.identity)
                case let .passed(passed):
                    PassedStops(stops: passed, isOpen: unfoldedBusId == vehicle?.id, toggle: toggleFold) { index in
                        passedRow(index: index, firstFolded: passed.lowerBound + 1, busMoved: progress != previous)
                    }
                    .transition(.identity)
                case let .bus(atStop):
                    BusGap(label: label, color: color, isAtStop: atStop)
                        .zIndex(1)
                        .accessibilityElement()
                        .accessibilityLabel(busLabel(progress))
                }
            }
        }
        // another bus of the line shows where it is in one step
        .animation(previous == nil ? nil : busAnimation, value: progress)
        // on the rows' own animation, so a rolling ETA moves with its row
        .animation(busAnimation, value: stopMinutes)
        .onChange(of: placed, initial: true) {
            if let placed {
                settled = placed
            }
        }
    }

    private var header: some View {
        HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
            Text("Stops")
                .dsSectionTitle()
            Text(stops.count, format: .number)
                .font(.headline)
                .foregroundStyle(.tertiary)
                .monospacedDigit()
            Spacer(minLength: 0)
        }
    }

    private var busAnimation: Animation {
        reduceMotion ? .easeInOut(duration: 0.2) : .snappy
    }

    private func toggleFold() {
        withAnimation(reduceMotion ? .easeInOut(duration: 0.2) : .spring(duration: 0.45, bounce: 0.25)) {
            unfoldedBusId = unfoldedBusId == vehicle?.id ? nil : vehicle?.id
        }
    }

    private func stopRow(index: Int, state: StopTimelineRow.State, rail: RailLook, liveBase: Int?) -> some View {
        let stop = stops[index]
        return StopTimelineRow(
            stop: stop,
            color: color,
            state: state,
            rail: rail,
            trailing: state == .passed ? "" : trailing(forStopAt: index, liveBase: liveBase),
            connections: state == .passed ? [] : connections(for: stop),
            expanded: expanded.contains(stop.id),
            onToggleExpanded: {
                withAnimation(.snappy) { expanded.formSymmetricDifference([stop.id]) }
            },
            onSelectRoute: onSelectRoute,
            onSelectStop: { onSelectStop(stop) }
        )
    }

    /// A stop behind the bus. One the pill unfolds comes out from the pill;
    /// one the bus has only now left (`busMoved`) is simply there, where it
    /// was as a stop ahead.
    private func passedRow(index: Int, firstFolded: Int, busMoved: Bool) -> some View {
        let fromPill = index >= firstFolded && !reduceMotion
        return stopRow(
            index: index, state: .passed,
            rail: RailLook(above: .none, below: .none, dot: index < firstFolded ? .origin : .passed),
            liveBase: nil
        )
        .transition(busMoved ? .identity : AnyTransition(
            FoldReveal(distance: fromPill ? CGFloat(index - firstFolded + 1) * StopTimelineRow.passedMinHeight : 0)
        ))
    }

    private var label: String {
        vehicle?.routeShortName ?? ""
    }

    private func busLabel(_ progress: BusProgress?) -> Text {
        switch progress {
        case let .between(after):
            Text("Line \(label), between \(stops[after].stopName) and \(stops[after + 1].stopName)")
        case let .at(index):
            Text("Line \(label) is at \(stops[index].stopName)")
        case nil:
            Text(verbatim: "")
        }
    }

    /// The rows top to bottom. A live bus is always the stops behind it as
    /// one row, the bus, then the stops ahead: as it moves a stop only ever
    /// leaves the top of the ones ahead, and no row changes place.
    private func timelineItems(_ progress: BusProgress?) -> [TimelineItem] {
        let last = stops.count - 1
        guard let progress else {
            return stops.indices.map { index in
                .stop(stops[index], index: index, state: .upcoming, rail: RailLook(
                    above: index == 0 ? .none : .ahead,
                    below: index == last ? .none : .ahead,
                    dot: index == 0 || index == last ? .filled : .hollow
                ))
            }
        }
        var items: [TimelineItem] = []
        let passed = progress.passedCount
        if passed > 0 {
            items.append(TimelineItem(id: "passed", kind: .passed(0 ..< passed)))
        }
        let atStop = progress == .at(passed)
        items.append(TimelineItem(id: "bus", kind: .bus(atStop: atStop)))
        for index in stops.indices.dropFirst(passed) {
            let isNext = index == passed
            items.append(.stop(stops[index], index: index, state: isNext ? .next : .upcoming, rail: RailLook(
                above: index == 0 ? .none : isNext && atStop ? .travelled : .ahead,
                below: index == last ? .none : .ahead,
                dot: isNext || index == last ? .filled : .hollow
            )))
        }
        return items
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

    /// Live bus → its minutes to the stop, or without them the gap between
    /// the stop's scheduled time and that of the stop it's at or just left,
    /// `liveBase`. Plain route → the clock time.
    private func trailing(forStopAt index: Int, liveBase: Int?) -> String {
        if vehicle != nil, let minutes = stopMinutes[stops[index].stopId] {
            return minutes.shortMinutes
        }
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

private struct TimelineItem: Identifiable {
    enum Kind {
        case stop(index: Int, state: StopTimelineRow.State, rail: RailLook)
        /// The stops behind the bus, by index.
        case passed(Range<Int>)
        case bus(atStop: Bool)
    }

    let id: String
    let kind: Kind

    static func stop(_ stop: PlainStopWithTime, index: Int, state: StopTimelineRow.State, rail: RailLook) -> Self {
        Self(id: stop.id, kind: .stop(index: index, state: state, rail: rail))
    }
}

/// One row's piece of the rail: the line above and below its dot, and the dot.
struct RailLook: Equatable {
    enum Segment: Equatable {
        case none
        /// Behind the bus: grey.
        case travelled
        /// Ahead of the bus, or a plain route: the line's colour.
        case ahead
    }

    enum Dot: Equatable {
        /// The first stop, once the bus has left it.
        case origin
        case passed
        /// The next stop and the termini.
        case filled
        case hollow
    }

    let above: Segment
    let below: Segment
    let dot: Dot
}

/// Draws a `RailLook` down a row's full height, its dot `dotCenterY` from the top.
struct TimelineRail: View {
    let look: RailLook
    let color: Color
    private let dotCenterY = StopTimelineRow.dotCenterY

    static let travelled = Color(.systemGray4)
    static let passedDot = Color(.systemGray3)

    var body: some View {
        VStack(spacing: 0) {
            segment(look.above)
                .frame(height: dotCenterY)
            segment(look.below)
        }
        .overlay(alignment: .top) {
            Color.clear
                .frame(width: StopTimelineRow.dotSize, height: dotCenterY * 2)
                .overlay { dot }
        }
        .frame(width: StopTimelineRow.dotSize)
        .accessibilityHidden(true)
    }

    @ViewBuilder
    private func segment(_ segment: RailLook.Segment) -> some View {
        switch segment {
        case .none:
            Color.clear.frame(width: StopTimelineRow.lineWidth)
        case .travelled:
            Rectangle().fill(Self.travelled).frame(width: StopTimelineRow.lineWidth)
        case .ahead:
            Rectangle().fill(color).frame(width: StopTimelineRow.lineWidth)
        }
    }

    @ViewBuilder
    private var dot: some View {
        let background = Color(.systemBackground)
        switch look.dot {
        case .origin:
            Circle().fill(background)
                .overlay(Circle().strokeBorder(Self.passedDot, lineWidth: 4))
                .frame(width: 18, height: 18)
        case .passed:
            Circle().fill(Self.passedDot).frame(width: 14, height: 14)
        case .filled:
            Circle().fill(color)
                .overlay(Circle().fill(background).frame(width: 8, height: 8))
                .frame(width: StopTimelineRow.dotSize, height: StopTimelineRow.dotSize)
        case .hollow:
            Circle().fill(background)
                .overlay(Circle().strokeBorder(color, lineWidth: 4))
                .frame(width: 18, height: 18)
        }
    }
}

/// A bus and where it was along the stops.
private struct SettledBus: Equatable {
    let busId: String
    let progress: BusProgress
}

/// A passed stop unfolding from the pill: it starts `distance` above its
/// place, around the pill, blurred and clear, and settles into its row.
private struct FoldReveal: Transition {
    let distance: CGFloat

    func body(content: Content, phase: TransitionPhase) -> some View {
        content
            .opacity(phase.isIdentity ? 1 : 0)
            .blur(radius: phase.isIdentity || distance == 0 ? 0 : 6)
            .offset(y: phase.isIdentity ? 0 : -distance)
    }
}

/// The live bus on the rail: the map's selected bus marker, with its lit rim
/// and shadow. The rail runs under it.
struct BusRailMarker: View {
    let label: String
    let color: Color

    static let size: CGFloat = 36

    var body: some View {
        Text(label)
            .font(.system(size: 13, weight: .heavy, design: .rounded))
            .monospacedDigit()
            .foregroundStyle(Color.onBrandFill)
            .lineLimit(1)
            .minimumScaleFactor(0.6)
            .padding(.horizontal, 2)
            .frame(width: Self.size - 6, height: Self.size - 6)
            .background(color, in: .circle)
            .padding(3)
            .background(color.mix(with: .black, by: 0.14), in: .circle)
            .litCard(cornerRadius: Self.size / 2, shadow: true)
    }
}

/// The bus on the rail, just above the stop it's heading to or standing at.
/// On its way it sits in the middle of an empty stretch of rail; at the stop
/// the stretch closes and the bus rides down onto the stop's dot, the same
/// marker all along.
private struct BusGap: View {
    let label: String
    let color: Color
    let isAtStop: Bool

    static let height: CGFloat = 56

    var body: some View {
        VStack(spacing: 0) {
            Rectangle().fill(TimelineRail.travelled)
            Rectangle().fill(color)
        }
        .frame(width: StopTimelineRow.lineWidth)
        .frame(width: StopTimelineRow.dotSize, height: isAtStop ? 0 : Self.height)
        .overlay(alignment: .top) {
            BusRailMarker(label: label, color: color)
                .frame(width: 0, height: 0)
                .offset(y: isAtStop ? StopTimelineRow.dotCenterY : Self.height / 2)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// The stops behind the bus on one grey rail: the first, then the rest, which
/// fold behind a "N stops passed" pill once there are two or more. One row
/// with one piece of rail, so the rail grows and shrinks with its stops.
private struct PassedStops<Row: View>: View {
    let stops: Range<Int>
    let isOpen: Bool
    let toggle: () -> Void
    @ViewBuilder let row: (Int) -> Row

    var body: some View {
        let folded = stops.dropFirst()
        VStack(alignment: .leading, spacing: 0) {
            row(stops.lowerBound)
            if folded.count >= 2 {
                pill(count: folded.count)
                    .transition(.opacity)
            }
            if folded.count == 1 || isOpen {
                ForEach(folded, id: \.self) { row($0) }
            }
        }
        .background(alignment: .topLeading) {
            Rectangle().fill(TimelineRail.travelled)
                .frame(width: StopTimelineRow.lineWidth)
                .padding(.top, StopTimelineRow.dotCenterY)
                .frame(width: StopTimelineRow.dotSize)
        }
    }

    private func pill(count: Int) -> some View {
        Button(action: toggle) {
            HStack(spacing: 5) {
                Text("\(count) stops passed")
                    .contentTransition(.numericText())
                    .monospacedDigit()
                Image(systemName: "chevron.down")
                    .font(.caption2.weight(.bold))
                    .rotationEffect(.degrees(isOpen ? 180 : 0))
            }
            .font(.footnote.weight(.bold))
            .foregroundStyle(.secondary)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(Color(.tertiarySystemFill), in: .capsule)
        }
        .buttonStyle(.plain)
        .accessibilityValue(isOpen ? Text("Expanded") : Text("Collapsed"))
        .padding(.leading, StopTimelineRow.dotSize + DS.Space.card - 2)
        .frame(maxWidth: .infinity, minHeight: 38, alignment: .topLeading)
    }
}

/// One stop on the Transit-style timeline: a bold continuous rail with its dot
/// on top. The name + time + chevron is tappable → the stop's detail; below
/// it, tappable chips for the other lines serving this stop (collapsed to a
/// few with a "+N" expander). A stop behind the bus is a quieter grey row.
struct StopTimelineRow: View {
    enum State {
        case passed
        /// The stop the bus is at or heading to: its time takes the line's colour.
        case next
        case upcoming
    }

    let stop: PlainStopWithTime
    let color: Color
    let state: State
    let rail: RailLook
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
    static let lineWidth: CGFloat = 10
    static let minHeight: CGFloat = 46
    static let passedMinHeight: CGFloat = 34

    private var nameOpticalCenter: CGFloat {
        let font = UIFont.preferredFont(forTextStyle: .headline)
        return (font.capHeight + font.xHeight) / 4
    }

    var body: some View {
        let _: Void = RenderProbe.hit("StopTimelineRow")
        let passed = state == .passed
        // the content alone sets the row's height and the rail fills it from
        // behind: a stretchy rail beside it left expanded chips short of room
        VStack(alignment: .leading, spacing: DS.Space.s) {
            Button(action: onSelectStop) {
                HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                    Text(stop.stopName)
                        .font(passed ? .subheadline.weight(.medium) : .headline)
                        .foregroundStyle(passed ? .secondary : .primary)
                        .lineLimit(2)
                        .minimumScaleFactor(0.85)
                    // the time and the chevron hug the name, not the far edge
                    if !trailing.isEmpty {
                        Text(trailing)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(state == .next ? AnyShapeStyle(color) : AnyShapeStyle(.secondary))
                            .monospacedDigit()
                            .contentTransition(.numericText(countsDown: true))
                            // its digits ride with the row: on their own they
                            // run ahead of it while the rows slide
                            .geometryGroup()
                            .layoutPriority(1)
                    }
                    if !passed {
                        Image(systemName: "chevron.right")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(.tertiary)
                            // on the name's optical middle: between the centre
                            // of its lowercase letters and of its capitals
                            .alignmentGuide(.firstTextBaseline) { $0[VerticalAlignment.center] + nameOpticalCenter }
                    }
                    Spacer(minLength: 0)
                }
                .frame(minHeight: passed ? Self.dotCenterY * 2 : nil)
            }
            .buttonStyle(.plain)
            connectionChips
        }
        .padding(.bottom, passed ? DS.Space.s : DS.Space.m)
        .padding(.leading, Self.dotSize + DS.Space.card)
        .frame(maxWidth: .infinity, minHeight: passed ? Self.passedMinHeight : Self.minHeight, alignment: .topLeading)
        .background(alignment: .topLeading) { TimelineRail(look: rail, color: color) }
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
