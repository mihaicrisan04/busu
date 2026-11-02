import SwiftUI

/// A direction of the line as the timetable shows it: where it's headed.
struct TimetableDirection: Identifiable, Equatable {
    let id: Int
    let destination: String
}

/// Today's departures as side-by-side wheels, one column per direction. One
/// shared band marks the centre row, which settles on each direction's next
/// departure: one past departure above it, two upcoming below. Tapping a column
/// or its header selects that direction.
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

    var body: some View {
        VStack(spacing: DS.Space.xs) {
            HStack(spacing: DS.Space.s) {
                ForEach(columns) { column in
                    header(column.direction)
                }
            }
            TimelineView(.everyMinute) { context in
                let now = context.date.minutesOfDay
                HStack(spacing: DS.Space.s) {
                    ForEach(columns) { column in
                        WheelColumn(departures: column.departures, now: now, rowHeight: rowHeight, color: color)
                            .contentShape(.rect)
                            .onTapGesture { onSelect(column.id) }
                    }
                }
                .background(alignment: .top) {
                    RoundedRectangle(cornerRadius: DS.Radii.badge)
                        .fill(Color(.tertiarySystemFill))
                        .frame(height: rowHeight)
                        .offset(y: rowHeight)
                }
            }
        }
        .animation(DS.Motion.snappy, value: selected)
    }

    private func header(_ direction: TimetableDirection) -> some View {
        let isSelected = direction.id == selected
        return Button {
            onSelect(direction.id)
        } label: {
            Text(verbatim: "→ \(direction.destination)")
                .font(.subheadline.weight(.bold))
                .foregroundStyle(isSelected ? AnyShapeStyle(color) : AnyShapeStyle(.tertiary))
                .lineLimit(1)
                .padding(.horizontal, DS.Space.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// One direction's wheel, or a dash in the band once its day is done.
private struct WheelColumn: View {
    let departures: [Departure]
    let now: Int
    let rowHeight: CGFloat
    let color: Color

    var body: some View {
        if let next = departures.firstIndex(where: { $0.minutesOfDay >= now }) {
            WheelScroll(departures: departures, now: now, next: next, rowHeight: rowHeight, color: color)
        } else {
            Text(verbatim: "–")
                .font(.title.weight(.heavy))
                .foregroundStyle(.tertiary)
                .padding(.horizontal, DS.Space.m)
                .frame(maxWidth: .infinity, alignment: .leading)
                .frame(height: rowHeight)
                .padding(.top, rowHeight)
                .frame(height: rowHeight * WheelScroll.visibleRows, alignment: .top)
        }
    }
}

/// Rows of equal height between a one-row spacer above and a two-row spacer
/// below, so a content offset of `i` rows puts departure `i` in the band.
private struct WheelScroll: View {
    static let visibleRows: CGFloat = 4

    let departures: [Departure]
    let now: Int
    let next: Int
    let rowHeight: CGFloat
    let color: Color

    @State private var position: ScrollPosition
    @State private var centred: Int
    @State private var phase: ScrollPhase = .idle
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(departures: [Departure], now: Int, next: Int, rowHeight: CGFloat, color: Color) {
        self.departures = departures
        self.now = now
        self.next = next
        self.rowHeight = rowHeight
        self.color = color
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
                ForEach(Array(departures.enumerated()), id: \.offset) { index, departure in
                    row(departure, isCentred: index == centred)
                }
                Color.clear.frame(height: rowHeight * (Self.visibleRows - 2))
            }
        }
        .frame(height: rowHeight * Self.visibleRows)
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
        .animation(reduceMotion ? nil : DS.Motion.snappy, value: centred)
    }

    private func row(_ departure: Departure, isCentred: Bool) -> some View {
        let isPast = departure.minutesOfDay < now
        let wait = departure.minutesOfDay - now
        return HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
            Text(departure.text)
                .font(.title.weight(.heavy))
                .monospacedDigit()
                .contentTransition(.numericText(value: Double(departure.minutesOfDay)))
                .foregroundStyle(isPast ? .tertiary : .primary)
            if isCentred, !isPast {
                Text(wait.shortMinutes)
                    .font(.subheadline.weight(.bold))
                    .monospacedDigit()
                    .contentTransition(.numericText(value: Double(wait)))
                    .foregroundStyle(color)
                    .transition(.opacity)
            }
        }
        .lineLimit(1)
        .minimumScaleFactor(0.6)
        .padding(.horizontal, DS.Space.m)
        .frame(maxWidth: .infinity, alignment: .leading)
        .frame(height: rowHeight)
        .visualEffect { [rowHeight, reduceMotion] content, proxy in
            // rows turn away from the band like a drum: smaller, tilted, fainter
            let distance = (proxy.frame(in: .scrollView).midY - rowHeight * 1.5) / rowHeight
            let falloff = min(abs(distance), 3)
            return content
                .scaleEffect(reduceMotion ? 1 : 1 - falloff * 0.08, anchor: .leading)
                .rotation3DEffect(
                    .degrees(reduceMotion ? 0 : -distance * 18),
                    axis: (x: 1, y: 0, z: 0),
                    perspective: 0.5
                )
                .opacity(1 - falloff * 0.3)
        }
    }
}

/// Snaps the wheel so a whole row always rests in the band.
private struct RowSnap: ScrollTargetBehavior {
    let rowHeight: CGFloat

    func updateTarget(_ target: inout ScrollTarget, context _: TargetContext) {
        target.rect.origin.y = (target.rect.minY / rowHeight).rounded() * rowHeight
    }
}
