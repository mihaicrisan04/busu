import SwiftUI

/// A direction of the line as the timetable shows it: the terminal its
/// departures leave from, the way Cluj's printed timetables label them, and
/// where it ends.
struct TimetableDirection: Identifiable, Equatable {
    let id: Int
    let origin: String
    let destination: String
}

/// Today's departures as side-by-side wheels, one per direction, each settled
/// on that direction's next departure: one past departure above it, two
/// upcoming below. Each wheel hangs between the terminal its times leave from
/// and the one the direction ends at. The wheels are narrow and centred so the
/// page still scrolls from the space around them. Tapping a wheel or its
/// terminals selects that direction.
struct DepartureWheel: View {
    struct Column: Identifiable, Equatable {
        let direction: TimetableDirection
        let departures: [Departure]

        var id: Int {
            direction.id
        }
    }

    let columns: [Column]
    let selected: Int
    let color: Color
    let onSelect: (Int) -> Void

    @ScaledMetric(relativeTo: .title) private var rowHeight: CGFloat = 44
    @ScaledMetric(relativeTo: .title) private var wheelWidth: CGFloat = 112

    var body: some View {
        TimelineView(.everyMinute) { context in
            let now = context.date.minutesOfDay
            HStack(alignment: .top, spacing: DS.Space.s) {
                ForEach(columns) { column in
                    VStack(spacing: DS.Space.xs) {
                        terminal(column.direction, origin: true)
                        WheelColumn(departures: column.departures, now: now, rowHeight: rowHeight)
                            .frame(width: wheelWidth)
                            .contentShape(.rect)
                            .onTapGesture { onSelect(column.id) }
                        terminal(column.direction, origin: false)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
        }
        .animation(DS.Motion.snappy, value: selected)
    }

    /// The selected direction's origin in the line colour and its destination
    /// in grey beneath the wheel; the other direction's both fainter.
    private func terminal(_ direction: TimetableDirection, origin: Bool) -> some View {
        let isSelected = direction.id == selected
        let style = switch (isSelected, origin) {
        case (true, true): AnyShapeStyle(color)
        case (true, false): AnyShapeStyle(.secondary)
        case (false, _): AnyShapeStyle(.tertiary)
        }
        return Button {
            onSelect(direction.id)
        } label: {
            Text(verbatim: origin ? "\(direction.origin) →" : direction.destination)
                .font(.subheadline.weight(.bold))
                .foregroundStyle(style)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(origin && isSelected ? .isSelected : [])
    }
}

/// `DepartureWheel`'s geometry in blocks while the timetable loads: the two
/// terminals and the next departure, with the rows around it fainter.
struct DepartureWheelSkeleton: View {
    let columns: Int

    @ScaledMetric(relativeTo: .title) private var rowHeight: CGFloat = 44
    @ScaledMetric(relativeTo: .title) private var wheelWidth: CGFloat = 112

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.s) {
            ForEach(0 ..< columns, id: \.self) { column in
                VStack(spacing: DS.Space.xs) {
                    SkeletonText(font: .subheadline.weight(.bold), height: 10, width: column == 0 ? 96 : 80)
                    VStack(spacing: 0) {
                        ForEach(0 ..< Int(WheelScroll.visibleRows), id: \.self) { row in
                            SkeletonBlock(cornerRadius: 8)
                                .frame(width: 84, height: 22)
                                .opacity(row == 1 ? 1 : 0.5)
                                .frame(height: rowHeight)
                        }
                    }
                    .frame(width: wheelWidth)
                    SkeletonText(font: .subheadline.weight(.bold), height: 10, width: column == 0 ? 72 : 88)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .accessibilityHidden(true)
    }
}

/// One direction's wheel, or a dash in the next departure's place once its
/// day is done.
private struct WheelColumn: View {
    let departures: [Departure]
    let now: Int
    let rowHeight: CGFloat

    var body: some View {
        if let next = departures.firstIndex(where: { $0.minutesOfDay >= now }) {
            WheelScroll(departures: departures, now: now, next: next, rowHeight: rowHeight)
        } else {
            Text(verbatim: "–")
                .font(.title.weight(.heavy))
                .foregroundStyle(.tertiary)
                .frame(maxWidth: .infinity)
                .frame(height: rowHeight)
                .padding(.top, rowHeight)
                .frame(height: rowHeight * WheelScroll.visibleRows, alignment: .top)
        }
    }
}

/// Rows of equal height between a one-row spacer above and a two-row spacer
/// below, so a content offset of `i` rows puts departure `i` second from the
/// top, where the next departure rests.
private struct WheelScroll: View {
    static let visibleRows: CGFloat = 4

    let departures: [Departure]
    let now: Int
    let next: Int
    let rowHeight: CGFloat

    @State private var position: ScrollPosition
    @State private var centred: Int
    @State private var phase: ScrollPhase = .idle
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(departures: [Departure], now: Int, next: Int, rowHeight: CGFloat) {
        self.departures = departures
        self.now = now
        self.next = next
        self.rowHeight = rowHeight
        _position = State(initialValue: ScrollPosition(y: CGFloat(next) * rowHeight))
        _centred = State(initialValue: next)
    }

    private var isUserScrolling: Bool {
        phase == .interacting || phase == .decelerating
    }

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                Color.clear.frame(height: rowHeight)
                // keyed by position, so a changed time rolls instead of swapping rows
                ForEach(Array(departures.enumerated()), id: \.offset) { _, departure in
                    row(departure)
                }
                Color.clear.frame(height: rowHeight * (Self.visibleRows - 2))
            }
        }
        .frame(height: rowHeight * Self.visibleRows)
        // rows dissolve at both ends instead of cutting off at the wheel's edge
        .mask {
            LinearGradient(
                stops: [
                    .init(color: .clear, location: 0),
                    .init(color: .black, location: 0.25),
                    .init(color: .black, location: 0.6),
                    .init(color: .clear, location: 1)
                ],
                startPoint: .top,
                endPoint: .bottom
            )
        }
        .scrollIndicators(.hidden)
        .scrollPosition($position)
        .scrollTargetBehavior(RowSnap(rowHeight: rowHeight))
        .onScrollGeometryChange(for: Int.self) { geo in
            Int((geo.contentOffset.y / rowHeight).rounded())
        } action: { _, index in
            centred = min(max(index, 0), departures.count - 1)
        }
        .onScrollPhaseChange { _, newPhase in
            phase = newPhase
        }
        .sensoryFeedback(.selection, trigger: centred) { _, _ in isUserScrolling }
        .onChange(of: next) { _, next in
            guard !isUserScrolling else { return }
            withAnimation(reduceMotion ? nil : DS.Motion.snappy) {
                position.scrollTo(y: CGFloat(next) * rowHeight)
            }
        }
        .animation(reduceMotion ? nil : DS.Motion.snappy, value: departures)
    }

    private func row(_ departure: Departure) -> some View {
        Text(departure.text)
            .font(.title.weight(.heavy))
            .monospacedDigit()
            .contentTransition(.numericText(value: Double(departure.minutesOfDay)))
            .foregroundStyle(departure.minutesOfDay < now ? .tertiary : .primary)
            .lineLimit(1)
            .minimumScaleFactor(0.6)
            .frame(maxWidth: .infinity)
            .frame(height: rowHeight)
            .visualEffect { [rowHeight, reduceMotion] content, proxy in
                // rows turn away from the next departure like a drum: smaller, tilted, fainter
                let distance = (proxy.frame(in: .scrollView).midY - rowHeight * 1.5) / rowHeight
                let falloff = min(abs(distance), 3)
                return content
                    .scaleEffect(reduceMotion ? 1 : 1 - falloff * 0.08)
                    .rotation3DEffect(
                        .degrees(reduceMotion ? 0 : -distance * 18),
                        axis: (x: 1, y: 0, z: 0),
                        perspective: 0.5
                    )
                    .opacity(1 - falloff * 0.3)
            }
    }
}

/// Snaps the wheel so a whole row always rests in the next departure's place.
private struct RowSnap: ScrollTargetBehavior {
    let rowHeight: CGFloat

    func updateTarget(_ target: inout ScrollTarget, context _: TargetContext) {
        target.rect.origin.y = (target.rect.minY / rowHeight).rounded() * rowHeight
    }
}
