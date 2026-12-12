import SwiftUI

/// The wheels-only timetable's motion.
enum DrumMotion {
    /// A day switch or a VoiceOver step: settles in about 450 ms.
    static let spin: Animation = .spring(response: 0.45, dampingFraction: 0.86)
    /// The other direction's drum starts this much after the selected one.
    static let stagger: Double = 0.04
    /// A day switch with Reduce Motion: the values crossfade in place.
    static let crossfadeDuration: Duration = .milliseconds(150)
    static let crossfade: Animation = .easeInOut(duration: 0.15)
    /// The drums giving way to the "doesn't run" note and back.
    static let ticks: Animation = .easeInOut(duration: 0.2)
    /// When a spin looks settled; its last sub-pixel tail runs on after.
    static let settled: Duration = .milliseconds(450)
}

/// The selected day's departures as side-by-side drums, one per direction,
/// each resting where the sheet's anchor rule puts it (`TimetableAnchor`).
/// A day switch spins every drum through a `DayStrip`, the selected one first.
/// A flick moves the anchor; tapping a drum or its terminals selects its
/// direction.
struct DepartureDrums: View {
    struct Column: Identifiable, Equatable {
        let direction: TimetableDirection
        let departures: [Departure]
        /// Nil shows the dash: the day has no departures.
        let resting: Int?

        var id: Int {
            direction.id
        }
    }

    let columns: [Column]
    let day: ServiceDay
    /// Now, on today: earlier rows are dimmed.
    let dimBefore: Int?
    /// The line doesn't run on `day`: the drums spin out to nothing.
    let isOff: Bool
    let selected: Int
    let color: Color
    let onSelect: (Int) -> Void
    /// A flick rested a drum on a departure: direction, minute.
    let onFlick: (Int, Int) -> Void
    /// VoiceOver stepped a drum to a departure: direction, minute.
    let onAdjust: (Int, Int) -> Void

    @ScaledMetric(relativeTo: .title) private var rowHeight: CGFloat = 40
    @ScaledMetric(relativeTo: .title) private var wheelWidth: CGFloat = 112

    var body: some View {
        let _: Void = RenderProbe.hit("DepartureDrums")
        HStack(alignment: .top, spacing: DS.Space.s) {
            ForEach(columns) { column in
                VStack(spacing: DS.Space.xs) {
                    terminal(column.direction, origin: true)
                    drum(column)
                    terminal(column.direction, origin: false)
                }
                .frame(maxWidth: .infinity)
            }
        }
        .animation(DS.Motion.snappy, value: selected)
    }

    private func terminal(_ direction: TimetableDirection, origin: Bool) -> some View {
        WheelTerminal(direction: direction, origin: origin, isSelected: direction.id == selected, color: color) {
            onSelect(direction.id)
        }
    }

    private func drum(_ column: Column) -> some View {
        Drum(
            input: Drum.Input(
                day: day,
                departures: column.departures,
                resting: column.resting,
                dimBefore: dimBefore,
                isOff: isOff
            ),
            isSelected: column.id == selected,
            rowHeight: rowHeight,
            onFlick: { onFlick(column.id, $0) }
        )
        // at the largest text sizes the columns share the width and the
        // times shrink, instead of pushing the page off screen
        .frame(maxWidth: wheelWidth)
        .contentShape(.rect)
        .onTapGesture { onSelect(column.id) }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: column.direction.origin))
        .accessibilityValue(Text(verbatim: TimetableAnchor.spokenValue(
            day: day,
            departure: column.resting.map { column.departures[$0] },
            dayIsDone: column.departures.last.map { last in
                column.resting == column.departures.count - 1 && dimBefore.map { last.serviceMinute < $0 } ?? false
            } ?? false
        )))
        .accessibilityAddTraits(column.id == selected ? .isSelected : [])
        .accessibilityAction { onSelect(column.id) }
        .accessibilityAdjustableAction { direction in
            let index = switch direction {
            case .increment: column.resting.map { $0 + 1 }
            case .decrement: column.resting.map { $0 - 1 } ?? column.departures.count - 1
            @unknown default: Int?.none
            }
            if let index, column.departures.indices.contains(index) {
                onAdjust(column.id, column.departures[index].serviceMinute)
            }
        }
    }
}

/// One direction's drum: a snapping scroll view of the day's departures, the
/// dash on a day without any, and the `DayStrip` that stands in for both while
/// a day switch is in flight. The scroll view jumps to the new day's landing
/// row, hidden, as the switch starts, so the hand-off at the end is a plain
/// swap of two identical frames.
private struct Drum: View {
    struct Input: Equatable {
        let day: ServiceDay
        let departures: [Departure]
        let resting: Int?
        let dimBefore: Int?
        let isOff: Bool
    }

    let input: Input
    let isSelected: Bool
    let rowHeight: CGFloat
    let onFlick: (Int) -> Void

    /// What the drum shows; trails `input` until `update` decides how to get there.
    @State private var shown: Input
    @State private var position: ScrollPosition
    @State private var centred: Int
    @State private var strip = DayStrip()
    /// The strip's animated offset, in rows. Never reset, so every switch
    /// starts from the value on screen.
    @State private var offset: Double = 0
    /// Only the newest switch lands.
    @State private var generation = 0
    @State private var landed = 0
    /// A spin is in its sub-pixel tail: the scroll view under the strip
    /// already takes a touch, and taking one ends the spin.
    @State private var catchable = false
    @State private var tracker = ScrollTracker()
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(input: Input, isSelected: Bool, rowHeight: CGFloat, onFlick: @escaping (Int) -> Void) {
        self.input = input
        self.isSelected = isSelected
        self.rowHeight = rowHeight
        self.onFlick = onFlick
        _shown = State(initialValue: input)
        _position = State(initialValue: ScrollPosition(y: CGFloat(input.resting ?? 0) * rowHeight))
        _centred = State(initialValue: input.resting ?? 0)
    }

    private var showsScroll: Bool {
        (!strip.isSpinning || catchable) && shown.resting != nil
    }

    private var showsDash: Bool {
        !strip.isSpinning && shown.resting == nil && !shown.isOff
    }

    var body: some View {
        ZStack(alignment: .top) {
            scroll
                // a fresh scroll view per day: one reused across a content swap
                // and a long jump can draw the old day's row positions
                .id(shown.day)
                .opacity(showsScroll ? 1 : 0)
                .allowsHitTesting(showsScroll)
            if showsDash {
                DrumRow(row: .dash, rowHeight: rowHeight)
                    .offset(y: rowHeight)
            }
            StripView(strip: strip, offset: offset, rowHeight: rowHeight, reduceMotion: reduceMotion, tracker: tracker)
        }
        .frame(height: rowHeight * CGFloat(DayStrip.rows), alignment: .top)
        // rows dissolve at both ends instead of cutting off at the drum's edge
        .mask {
            LinearGradient(
                stops: [
                    .init(color: .clear, location: 0),
                    .init(color: .black, location: 0.14),
                    .init(color: .black, location: 0.72),
                    .init(color: .clear, location: 1)
                ],
                startPoint: .top,
                endPoint: .bottom
            )
        }
        .onChange(of: input) { _, new in update(to: new) }
        .sensoryFeedback(.selection, trigger: landed)
    }

    /// Rows between a one-row spacer above and a four-row spacer below, so a
    /// content offset of `i` rows rests departure `i` second from the top. The
    /// spacers sit outside the lazy stack, which would size them as rows
    /// until they're laid out and clamp an offset near the end of the day.
    private var scroll: some View {
        ScrollView {
            VStack(spacing: 0) {
                Color.clear.frame(height: rowHeight)
                LazyVStack(spacing: 0) {
                    // keyed by position, so a refreshed time rolls instead of swapping rows
                    ForEach(Array(shown.departures.enumerated()), id: \.offset) { _, departure in
                        let isPast = shown.dimBefore.map { departure.serviceMinute < $0 } ?? false
                        DrumRow(row: .departure(departure, isPast: isPast), rowHeight: rowHeight)
                            .visualEffect { [rowHeight, reduceMotion] content, proxy in
                                content.drumFalloff(
                                    distance: (proxy.frame(in: .scrollView).midY - rowHeight * 1.5) / rowHeight,
                                    rowHeight: rowHeight,
                                    reduceMotion: reduceMotion
                                )
                            }
                    }
                }
                Color.clear.frame(height: rowHeight * CGFloat(DayStrip.rows - 2))
            }
        }
        .frame(height: rowHeight * CGFloat(DayStrip.rows))
        .scrollIndicators(.hidden)
        .scrollPosition($position)
        .scrollTargetBehavior(RowSnap(rowHeight: rowHeight))
        .onScrollGeometryChange(for: Double.self) { geo in
            geo.contentOffset.y / rowHeight
        } action: { _, rows in
            tracker.rows = rows
            let index = min(max(Int(rows.rounded()), 0), max(shown.departures.count - 1, 0))
            guard index != centred else { return }
            centred = index
            if tracker.userDriven, shown.departures.indices.contains(index) {
                onFlick(shown.departures[index].serviceMinute)
            }
        }
        // a position set while the content was shorter (a schedule arriving
        // in two steps) is clamped; put the resting row back once it fits
        .onScrollGeometryChange(for: CGFloat.self) { $0.contentSize.height } action: { _, _ in
            if let resting = shown.resting, !tracker.userDriven, abs(tracker.rows - Double(resting)) > 0.01 {
                scroll(to: resting, animation: nil)
            }
        }
        .onScrollPhaseChange { _, phase in
            switch phase {
            case .interacting:
                tracker.userDriven = true
                if strip.isSpinning {
                    generation += 1
                    settleStrip()
                }
            case .idle: tracker.userDriven = false
            default: break
            }
        }
        .sensoryFeedback(.selection, trigger: centred) { _, _ in tracker.userDriven }
    }

    private func update(to new: Input) {
        let old = shown
        if new.day != old.day || new.isOff != old.isOff {
            switchDay(from: old, to: new)
        } else if new.departures != old.departures {
            // a refreshed timetable rolls its changed times into place
            withAnimation(reduceMotion ? nil : DS.Motion.snappy) { shown = new }
            if let resting = new.resting, !tracker.userDriven {
                scroll(to: resting, animation: nil)
            }
        } else {
            withTransaction(.still) { shown = new }
            if new.resting != old.resting {
                follow(new.resting, wasDash: old.resting == nil)
            }
        }
    }

    /// The anchor moved on the same day: the drum springs there. A flick's
    /// own anchor writes land here too and are left alone.
    private func follow(_ resting: Int?, wasDash: Bool) {
        guard let resting, !tracker.userDriven else { return }
        if strip.isSpinning {
            generation += 1
            settleStrip()
        } else if resting == centred, !wasDash {
            return
        }
        let animated = !reduceMotion && !wasDash
        scroll(to: resting, animation: animated ? DrumMotion.spin : nil)
    }

    private func scroll(to index: Int, animation: Animation?) {
        tracker.userDriven = false
        let top = CGFloat(index) * rowHeight
        if let animation {
            withAnimation(animation) { position.scrollTo(y: top) }
        } else {
            withTransaction(.still) { position.scrollTo(y: top) }
        }
    }

    /// Spins the strip from what's on screen (mid-flick included) to the new
    /// day's landing rows; the hidden scroll view is already there.
    private func switchDay(from old: Input, to new: Input) {
        generation += 1
        let switchId = generation
        tracker.userDriven = false
        guard let spin = DaySpin(from: old.day, to: new.day), !old.isOff else {
            // leaving a day the line doesn't run: the wheels fade in where they land
            catchable = false
            withTransaction(.still) {
                shown = new
                strip.settle()
                if let resting = new.resting {
                    position.scrollTo(y: CGFloat(resting) * rowHeight)
                }
            }
            return
        }
        var current = DayStrip.dash
        var drift = 0.0
        if old.resting != nil, !old.departures.isEmpty {
            let index = min(max(Int(tracker.rows.rounded()), 0), old.departures.count - 1)
            current = DayStrip.window(old.departures, resting: index, dimBefore: old.dimBefore)
            drift = tracker.rows - Double(index)
        }
        let next = if new.isOff {
            DayStrip.empty
        } else if let resting = new.resting {
            DayStrip.window(new.departures, resting: resting, dimBefore: new.dimBefore)
        } else {
            DayStrip.dash
        }
        catchable = false
        withTransaction(.still) {
            shown = new
            if let resting = new.resting {
                position.scrollTo(y: CGFloat(resting) * rowHeight)
            }
            strip.spin(
                reduceMotion ? nil : spin,
                from: current,
                drift: reduceMotion ? 0 : drift,
                to: next,
                drawn: tracker.stripOffset
            )
        }
        let animation = reduceMotion
            ? DrumMotion.crossfade
            : DrumMotion.spin.delay(isSelected ? 0 : DrumMotion.stagger)
        withAnimation(animation, completionCriteria: .removed) {
            offset = strip.target
        } completion: {
            land(switchId)
        }
        // the drum looks landed: tick once, and let a touch take over the tail
        let looksSettled = reduceMotion
            ? DrumMotion.crossfadeDuration
            : DrumMotion.settled + .seconds(isSelected ? 0 : DrumMotion.stagger)
        Task { @MainActor in
            try? await Task.sleep(for: looksSettled)
            guard switchId == generation else { return }
            catchable = strip.isSpinning
            if isSelected {
                landed += 1
            }
        }
    }

    /// The spring has fully settled, so the strip rests exactly where the
    /// scroll view does: the swap moves nothing.
    private func land(_ switchId: Int) {
        guard switchId == generation else { return }
        settleStrip()
    }

    private func settleStrip() {
        catchable = false
        withTransaction(.still) { strip.settle() }
    }
}

/// Per-frame scroll state the drum reads but never renders: a reference, so
/// writing it doesn't invalidate the view.
private final class ScrollTracker {
    /// Content offset in rows.
    var rows: Double = 0
    /// The strip's offset as last drawn: where a retarget starts from.
    var stripOffset: Double = 0
    /// The rider is dragging or the drag is still decelerating; programmatic
    /// moves clear it, so they never write the anchor or tick a haptic.
    var userDriven = false
}

/// The rows of a day switch in flight, positioned by the animated offset and
/// turned with the same falloff as the scroll view's rows. Animatable, so the
/// body runs per frame — over at most 18 rows — and reports the drawn offset
/// to the drum's tracker for the next retarget.
private struct StripView: View, Animatable {
    let strip: DayStrip
    var offset: Double
    let rowHeight: CGFloat
    let reduceMotion: Bool
    let tracker: ScrollTracker

    var animatableData: Double {
        get { offset }
        set { offset = newValue }
    }

    var body: some View {
        rows(at: drawn(offset))
    }

    /// Notes the offset this frame draws, for the drum's next retarget.
    private func drawn(_ offset: Double) -> Double {
        tracker.stripOffset = offset
        return offset
    }

    private func rows(at offset: Double) -> some View {
        ZStack(alignment: .top) {
            ForEach(strip.groups) { group in
                let alpha = group.alpha(at: offset)
                ForEach(0 ..< DayStrip.rows, id: \.self) { index in
                    if let row = group.rows[index] {
                        let slot = group.slot(ofRow: index, offset: offset)
                        DrumRow(row: row, rowHeight: rowHeight)
                            .visualEffect { [rowHeight, reduceMotion] content, _ in
                                content.drumFalloff(
                                    distance: slot - 1,
                                    rowHeight: rowHeight,
                                    reduceMotion: reduceMotion
                                )
                            }
                            .opacity(alpha)
                            .offset(y: slot * rowHeight)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        // covers the scroll view waiting underneath during the spin's tail
        .background(strip.isSpinning ? Color(.systemGroupedBackground) : .clear)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// One drum row: a departure, dimmed once gone on today, or the dash.
struct DrumRow: View {
    let row: DayStrip.Row
    let rowHeight: CGFloat

    var body: some View {
        Group {
            switch row {
            case let .departure(departure, isPast):
                Text(departure.text)
                    .contentTransition(.numericText(value: Double(departure.serviceMinute)))
                    .foregroundStyle(isPast ? .tertiary : .primary)
            case .dash:
                Text(verbatim: "–")
                    .foregroundStyle(.tertiary)
            }
        }
        .font(.title.weight(.heavy))
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.6)
        .frame(maxWidth: .infinity)
        .frame(height: rowHeight)
    }
}

/// How a drum's rows turn away from the resting row, by distance in rows:
/// they ride a wheel seen from the front, turning and closing up toward its
/// edge, and fade. The scroll view and the day strip both read it, so a
/// switch hands over without a jump.
enum DrumFalloff {
    /// The wheel's radius in rows: big, so only a gentle slice of it shows.
    static let radius = 7.0
    /// Opacity at 0 to 4 rows away.
    static let opacities: [Double] = [1, 0.8, 0.62, 0.45, 0.3]
    private static let farthest = opacities.count - 1

    /// Radians round the wheel, stopping at its top and bottom.
    private static func angle(_ distance: Double) -> Double {
        min(max(distance / radius, -.pi / 2), .pi / 2)
    }

    /// Rows a row moves from its place in the list to its place on the wheel.
    /// Past the wheel's edge rows keep going in a straight line, off screen.
    static func shift(_ distance: Double) -> Double {
        let angle = angle(distance)
        return radius * sin(angle) - radius * angle
    }

    /// Farther round the wheel is farther away, so a little smaller.
    static func scale(_ distance: Double) -> Double {
        3 / (4 - cos(angle(distance)))
    }

    static func opacity(_ distance: Double) -> Double {
        let away = min(abs(distance), Double(farthest))
        let lower = Int(away)
        let upper = min(lower + 1, farthest)
        return opacities[lower] + (opacities[upper] - opacities[lower]) * (away - Double(lower))
    }

    /// Degrees about the horizontal axis.
    static func tilt(_ distance: Double) -> Double {
        -angle(distance) * 180 / .pi
    }
}

extension VisualEffect {
    /// `DrumFalloff` at `distance` rows from the resting row, for a row
    /// `rowHeight` tall; Reduce Motion keeps only the fade.
    func drumFalloff(distance: Double, rowHeight: Double, reduceMotion: Bool) -> some VisualEffect {
        scaleEffect(reduceMotion ? 1 : DrumFalloff.scale(distance))
            .rotation3DEffect(
                .degrees(reduceMotion ? 0 : DrumFalloff.tilt(distance)),
                axis: (x: 1, y: 0, z: 0),
                perspective: 0.2
            )
            .offset(y: reduceMotion ? 0 : DrumFalloff.shift(distance) * rowHeight)
            .opacity(DrumFalloff.opacity(distance))
    }
}

extension Transaction {
    /// Applies a change in one frame, whatever animation is around it.
    static var still: Transaction {
        var transaction = Transaction()
        transaction.disablesAnimations = true
        return transaction
    }
}

/// A wheel's terminal: the selected direction's origin in the line colour and
/// its destination in grey beneath the wheel; the other direction's both
/// fainter. Tapping it selects the direction.
struct WheelTerminal: View {
    let direction: TimetableDirection
    let origin: Bool
    let isSelected: Bool
    let color: Color
    let action: () -> Void

    var body: some View {
        let style = switch (isSelected, origin) {
        case (true, true): AnyShapeStyle(color)
        case (true, false): AnyShapeStyle(.secondary)
        case (false, _): AnyShapeStyle(.tertiary)
        }
        Button(action: action) {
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

/// Snaps the wheel so a whole row always rests in the next departure's place.
struct RowSnap: ScrollTargetBehavior {
    let rowHeight: CGFloat

    func updateTarget(_ target: inout ScrollTarget, context _: TargetContext) {
        target.rect.origin.y = (target.rect.minY / rowHeight).rounded() * rowHeight
    }
}

/// A direction of the line as the timetable shows it: the terminal its
/// departures leave from, the way Cluj's printed timetables label them, and
/// where it ends.
struct TimetableDirection: Identifiable, Equatable {
    let id: Int
    let origin: String
    let destination: String
}

/// The drums' geometry in blocks while the timetable loads: the two
/// terminals and the resting row, with the rows around it fainter.
struct DepartureWheelSkeleton: View {
    let columns: Int

    @ScaledMetric(relativeTo: .title) private var rowHeight: CGFloat = 40
    @ScaledMetric(relativeTo: .title) private var wheelWidth: CGFloat = 112

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.s) {
            ForEach(0 ..< columns, id: \.self) { column in
                VStack(spacing: DS.Space.xs) {
                    SkeletonText(font: .subheadline.weight(.bold), height: 10, width: column == 0 ? 96 : 80)
                    VStack(spacing: 0) {
                        ForEach(0 ..< DayStrip.rows, id: \.self) { row in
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
