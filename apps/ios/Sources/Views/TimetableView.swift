import SwiftUI

/// The line's timetable, in the style Settings → Developer picks (Release
/// ships `TimetableStyle.shipping`).
///
/// Wheels only: a title row carrying the line's actions and the native day
/// switcher (Mon–Fri / Sat / Sun) driving a drum per direction. Debug builds
/// can bring back the hour rail under them, which shows the whole day, jumps
/// the drums to any hour and carries a Now chip. The drums keep the time of
/// day across days (`TimetableAnchor`).
///
/// Classic: today's departure wheel for every direction, then the day
/// switcher over an old-school printed-style grid for the selected direction
/// — a shaded hour column on the left and that hour's minutes on the right.
/// Today's tab shows the full day: passed departures dimmed, the next one
/// highlighted.
///
/// Not internally scrollable — it lays out inline and grows the page. The
/// title row always renders; a line with no published timetable gets a calm
/// note in its place.
struct TimetableView: View {
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let directionId: Int
    /// The directions the wheel offers, in column order — just the bus's own
    /// for a live bus.
    let directions: [TimetableDirection]
    let shortName: String
    let color: Color
    /// Owned by the sheet so the picked day survives a direction flip.
    @Binding var day: ServiceDay
    /// Each direction's anchor minute (wheels only): where its drum rests on
    /// any day. A missing entry follows now. Owned by the sheet; nil keeps
    /// them here (the state gallery).
    var anchors: Binding<[Int: Int]>?
    /// Live scroll position from the host sheet — drives the sticky column
    /// header. Nil (previews, other hosts) renders the header in place.
    var scrollMetrics: ScrollMetrics?
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    /// The swap button, a wheel column and the sheet's title menu all pick the
    /// direction through here.
    var onSelectDirection: (Int) -> Void = { _ in }
    /// Every minute sits in the same fixed cell — wide enough for the next-departure
    /// pill — so the minutes line up in columns down the table and the pill never
    /// reaches into a neighbour.
    @ScaledMetric(relativeTo: .callout) private var minuteCellWidth: CGFloat = 32
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var localAnchors: [Int: Int] = [:]
    @State private var indexCache = TimetableIndexCache()

    private func row(_ day: ServiceDay) -> PlainSchedule? {
        schedule.first { $0.serviceDay == day.rawValue }
    }

    private var hasNoTimetable: Bool {
        schedule.isEmpty && !isLoading
    }

    private var otherDirection: Int? {
        directions.first { $0.id != directionId }?.id
    }

    var body: some View {
        switch TimetableStyle.current {
        case .wheels: wheelsBody
        case .classic: classicBody
        }
    }

    /// Room under the rail's hour labels before the next section, as in Paper.
    private static let wheelsBottom = DS.Space.xl

    private var wheelsBody: some View {
        VStack(alignment: .leading, spacing: DS.Space.card) {
            titleRow
                .padding(.horizontal)
            if hasNoTimetable {
                noTimetable
            } else if !schedule.isEmpty {
                WheelsTimetable(
                    index: indexCache.index(for: schedule),
                    directionId: directionId,
                    directions: directions,
                    shortName: shortName,
                    color: color,
                    day: $day,
                    anchors: anchors ?? $localAnchors,
                    onSelectDirection: onSelectDirection
                )
                .padding(.bottom, Self.wheelsBottom)
            } else {
                wheelsLoading
                    .padding(.bottom, Self.wheelsBottom)
            }
        }
        .animation(Skeleton.crossfade, value: schedule.isEmpty)
    }

    /// The switcher, drums and rail in blocks, laid out where they'll land.
    private var wheelsLoading: some View {
        VStack(spacing: DS.Space.l) {
            SkeletonBlock(cornerRadius: 9)
                .frame(height: 32)
            DepartureWheelSkeleton(columns: max(directions.count, 1), rows: DayStrip.rows)
            if TimetableStyle.showsHourRail {
                VStack(spacing: DS.Space.s) {
                    SkeletonBlock(cornerRadius: 4)
                        .frame(height: 20)
                    HStack(spacing: 0) {
                        ForEach(0 ..< 6, id: \.self) { _ in
                            SkeletonBlock(cornerRadius: 3)
                                .frame(width: 16, height: 10)
                                .frame(maxWidth: .infinity)
                        }
                    }
                }
                .padding(.top, DS.Space.xl - DS.Space.l)
            }
        }
        .padding(.horizontal)
        .transition(.opacity)
    }

    private var classicBody: some View {
        VStack(alignment: .leading, spacing: DS.Space.card) {
            titleRow
                .padding(.horizontal)
            if hasNoTimetable {
                noTimetable
            } else if !schedule.isEmpty {
                wheel
                    .padding(.horizontal)
                Picker("Service day", selection: $day) {
                    ForEach(ServiceDay.allCases) { day in
                        Text(day.shortLabel).tag(day)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)
                // crossfades on a direction flip; the wheel above stays put
                ZStack(alignment: .top) {
                    content
                        .id(directionId)
                        .transition(.opacity)
                }
                // a refreshed timetable rolls its changed minutes into place
                .animation(reduceMotion ? nil : DS.Motion.snappy, value: schedule)
            } else {
                loading
            }
        }
        .animation(Skeleton.crossfade, value: schedule.isEmpty)
    }

    /// The wheel, day switcher and grid in blocks, laid out where they'll land.
    private var loading: some View {
        VStack(alignment: .leading, spacing: DS.Space.card) {
            DepartureWheelSkeleton(columns: max(directions.count, 1))
                .padding(.horizontal)
            SkeletonBlock(cornerRadius: 9)
                .frame(height: 32)
                .padding(.horizontal)
            VStack(spacing: 0) {
                Color.clear.frame(height: headerHeight)
                SkeletonRows(count: 6) { index in
                    VStack(spacing: 0) {
                        hairline
                        HStack(spacing: 0) {
                            SkeletonBlock(cornerRadius: 5)
                                .frame(width: 26, height: 16)
                                .frame(width: hourColumnWidth)
                            Rectangle().fill(color.opacity(0.2)).frame(width: 1)
                            HStack(spacing: minuteCellWidth - minuteDigitsWidth) {
                                ForEach(0 ..< 3 + index % 4, id: \.self) { _ in
                                    SkeletonBlock(cornerRadius: 4)
                                        .frame(width: minuteDigitsWidth, height: 12)
                                }
                            }
                            .padding(.leading, DS.Space.card)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .frame(height: 46)
                    }
                }
                hairline
            }
        }
        .transition(.opacity)
    }

    private var titleRow: some View {
        HStack(spacing: DS.Space.s) {
            Text("Timetable")
                .dsSectionTitle()
                .frame(maxWidth: .infinity, alignment: .leading)
            if let otherDirection {
                actionButton("Swap direction") {
                    onSelectDirection(otherDirection)
                } label: {
                    Image(systemName: "arrow.up.arrow.down")
                }
            }
            FavoriteStarButton(isFavorite: isFavorite, color: color, action: onToggleFavorite)
        }
    }

    private func actionButton(
        _ label: LocalizedStringKey,
        action: @escaping () -> Void,
        @ViewBuilder label glyph: () -> some View
    ) -> some View {
        Button(action: action) {
            glyph().modifier(SheetActionGlyph(color: color))
        }
        .sheetActionCircle()
        .accessibilityLabel(label)
    }

    private var wheel: some View {
        let today = row(.current)
        return DepartureWheel(
            columns: directions.map { direction in
                DepartureWheel.Column(
                    direction: direction,
                    // side by side, each wheel shows only its own column, never
                    // the other direction's times under its terminals
                    departures: today?.departures(directionId: direction.id, fallingBack: directions.count == 1) ?? []
                )
            },
            selected: directionId,
            color: color,
            onSelect: onSelectDirection
        )
    }

    /// Lines without a scraped timetable (school, metropolitan, a few urban
    /// ones) still run live — say so instead of leaving the section blank.
    private var noTimetable: some View {
        StatusView.noTimetable
    }

    private struct StickyHeader<Header: View>: View {
        @ObservedObject var metrics: ScrollMetrics
        let tableTop: CGFloat
        let maxTravel: CGFloat
        @ViewBuilder var header: () -> Header

        var body: some View {
            header()
                .offset(y: max(0, min(metrics.top - tableTop, maxTravel)))
        }
    }

    @ViewBuilder
    private var content: some View {
        if let row = row(day) {
            let departures = row.departures(directionId: directionId)
            if departures.isEmpty {
                StatusView.noDepartures
                    .padding(.horizontal)
            } else {
                table(departures)
            }
        } else {
            StatusView.dayOff(
                line: shortName,
                day: day,
                runsOn: ServiceDay.allCases.filter { row($0) != nil }
            ) { day = $0 }
        }
    }

    private func table(_ departures: [Departure]) -> some View {
        // hour grouping only depends on the departures — keep it out of the
        // TimelineView closure so the minute tick doesn't regroup the whole day;
        // grouped by service hour so 00 and 01 follow 23
        let byHour = Dictionary(grouping: departures) { $0.serviceMinute / 60 }.sorted { $0.key < $1.key }
        return TimelineView(.everyMinute) { context in
            let clock = ServiceClock(context.date)
            let isToday = day == clock.day
            let now = clock.minute
            let nextId = isToday ? departures.first(where: { $0.serviceMinute >= now })?.id : nil

            VStack(spacing: 0) {
                // layout placeholder — the real header floats in the overlay so
                // it can stick to the viewport top while the rows scroll under
                Color.clear.frame(height: headerHeight)
                ForEach(byHour, id: \.key) { group in
                    hairline
                    hourRow(
                        hour: group.key % 24,
                        minutes: group.value,
                        isToday: isToday,
                        now: now,
                        nextId: nextId
                    )
                }
                hairline
            }
            .overlay(alignment: .top) { stickyHeader }
        }
    }

    private let headerHeight: CGFloat = 28
    private let hourColumnWidth: CGFloat = 60

    /// Full-bleed row separator, tinted with the route colour so the grid reads
    /// as part of the line's page rather than a boxed table.
    private var hairline: some View {
        Rectangle().fill(color.opacity(0.2)).frame(height: 1)
    }

    /// HTML-style sticky header: pinned below the nav bar while the table is in
    /// view, released once the table's bottom pushes it out. Opaque page
    /// background so rows vanish under it while stuck. The table's own position
    /// is measured in the scroll content's space (scroll-invariant); the live
    /// viewport top comes from `scrollMetrics`, observed only by the small
    /// header subview so scrolling re-renders nothing else.
    private var stickyHeader: some View {
        GeometryReader { geo in
            StickyHeader(
                metrics: scrollMetrics ?? ScrollMetrics(),
                tableTop: geo.frame(in: .named(RouteSheet.contentSpace)).minY,
                maxTravel: geo.size.height - headerHeight
            ) {
                columnHeader
                    .background(Color(.systemGroupedBackground))
                    .overlay(alignment: .bottom) { hairline }
            }
        }
    }

    /// "Hour | Minutes" legend, with where the departures leave from on the
    /// right: the table reads as hour on the left, that hour's minutes on the
    /// right, which isn't obvious without it.
    private var columnHeader: some View {
        HStack(spacing: 0) {
            Text("Hour")
                .frame(width: hourColumnWidth)
            Rectangle().fill(color.opacity(0.2)).frame(width: 1)
            Text("Minutes")
                .padding(.horizontal, DS.Space.card)
            Spacer(minLength: DS.Space.s)
            Text(verbatim: "\(origin) →")
                .foregroundStyle(color)
                .lineLimit(1)
                .padding(.trailing)
        }
        .font(.caption2.weight(.semibold))
        .textCase(.uppercase)
        .foregroundStyle(.secondary)
        .frame(height: headerHeight)
    }

    private var origin: String {
        directions.first { $0.id == directionId }?.origin ?? ""
    }

    private func hourRow(hour: Int, minutes: [Departure], isToday: Bool, now: Int, nextId: Int?) -> some View {
        HStack(spacing: 0) {
            Text(String(format: "%02d", hour))
                .font(.title3.weight(.heavy))
                .monospacedDigit()
                .foregroundStyle(color)
                .frame(width: hourColumnWidth)
                .frame(maxHeight: .infinity)
            Rectangle().fill(color.opacity(0.2)).frame(width: 1)
            FlowLayout(spacing: 0, rowSpacing: DS.Space.xs) {
                // keyed by position, so a changed time rolls instead of swapping cells
                ForEach(Array(minutes.enumerated()), id: \.offset) { _, departure in
                    minute(
                        departure,
                        isPast: isToday && departure.serviceMinute < now,
                        isNext: departure.id == nextId
                    )
                }
            }
            // the cell's own inset lines the first minute up with the legend
            .padding(.leading, DS.Space.card - minuteInset)
            .padding(.trailing, DS.Space.s)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(minHeight: 46)
        .fixedSize(horizontal: false, vertical: true)
    }

    private func minute(_ departure: Departure, isPast: Bool, isNext: Bool) -> some View {
        Text(String(format: "%02d", departure.minute))
            .font(.callout.weight(isNext ? .heavy : .medium))
            .monospacedDigit()
            .contentTransition(.numericText(value: Double(departure.minute)))
            // a hierarchical style, not opacity: the map's glass sheet draws
            // .primary vibrantly and ignores an opacity on top of it
            .foregroundStyle(
                isNext ? AnyShapeStyle(.white) : isPast ? AnyShapeStyle(.tertiary) : AnyShapeStyle(.primary)
            )
            .lineLimit(1)
            .fixedSize()
            .padding(.vertical, 3)
            .frame(width: minuteCellWidth)
            .background {
                if isNext {
                    Capsule().fill(color)
                }
            }
    }

    /// Space between a cell's edge and its two digits.
    private var minuteInset: CGFloat {
        (minuteCellWidth - minuteDigitsWidth) / 2
    }

    @ScaledMetric(relativeTo: .callout) private var minuteDigitsWidth: CGFloat = 20
}

/// The wheels-only timetable under the title row: the day switcher, a drum per
/// direction and, in Debug with the toggle on, the hour rail, or the "doesn't
/// run" note in their place at their height. Owns the rules for writing
/// anchors: a flick moves its own drum's, the rail moves both, the rail's Now
/// chip clears them.
private struct WheelsTimetable: View {
    let index: TimetableIndex
    let directionId: Int
    let directions: [TimetableDirection]
    let shortName: String
    let color: Color
    @Binding var day: ServiceDay
    @Binding var anchors: [Int: Int]
    let onSelectDirection: (Int) -> Void

    @State private var jump = DrumJump.spring
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(spacing: DS.Space.l) {
            Picker("Service day", selection: $day) {
                ForEach(ServiceDay.allCases) { day in
                    Text(day.shortLabel).tag(day)
                }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)
            TimelineView(.everyMinute) { context in
                let clock = ServiceClock(context.date)
                wheels(now: clock.minute, today: clock.day)
                    .onChange(of: clock.day) { old, new in
                        // at 03:00 a tab following now moves on to the new service day
                        if day == old, anchors.isEmpty {
                            day = new
                        }
                    }
            }
        }
    }

    private func wheels(now: Int, today: ServiceDay) -> some View {
        let isToday = day == today
        let isOff = !index.runs(on: day)
        let columns = columns(now: now, today: today)
        let selected = columns.first { $0.id == directionId } ?? columns.first
        let showsRail = TimetableStyle.showsHourRail
        // the tallest "doesn't run" note the line can show sizes the area with
        // the drums, so switching to a day off never moves Stops
        return ZStack(alignment: .top) {
            ForEach(ServiceDay.allCases.filter { !index.runs(on: $0) }) { offDay in
                dayOffNote(offDay).hidden().accessibilityHidden(true)
            }
            VStack(spacing: DS.Space.xl) {
                drums(columns, dimBefore: isToday ? now : nil, isOff: isOff)
                if showsRail {
                    rail(columns, selected: selected, isToday: isToday, now: now)
                }
            }
            .padding(.horizontal)
            .opacity(isOff ? 0 : 1)
            .accessibilityHidden(isOff)
        }
        // centred where the drums were
        .overlay {
            if isOff {
                dayOffNote(day)
                    .transition(.opacity)
            }
        }
        // the drums spin out first, then the note fades in where they were
        .animation(
            reduceMotion ? DrumMotion.crossfade : DrumMotion.ticks.delay(isOff ? 0.3 : 0),
            value: isOff
        )
    }

    private func dayOffNote(_ offDay: ServiceDay) -> StatusView {
        StatusView.dayOff(line: shortName, day: offDay, runsOn: ServiceDay.allCases.filter(index.runs)) { day = $0 }
    }

    private func drums(_ columns: [DepartureDrums.Column], dimBefore: Int?, isOff: Bool) -> some View {
        DepartureDrums(
            columns: columns,
            day: day,
            dimBefore: dimBefore,
            isOff: isOff,
            selected: directionId,
            jump: jump,
            color: color,
            onSelect: onSelectDirection,
            onFlick: { direction, minute in
                var moved = anchors
                moved[direction] = minute
                write(moved)
            },
            onAdjust: { direction, minute in
                var moved = anchors
                moved[direction] = minute
                write(moved, jump: .spring)
            }
        )
    }

    private func rail(
        _ columns: [DepartureDrums.Column],
        selected: DepartureDrums.Column?,
        isToday: Bool,
        now: Int
    ) -> some View {
        let thumb = selected.flatMap { column in column.resting.map { column.departures[$0].serviceMinute } }
        let leftNow = selected.map { $0.resting != TimetableAnchor.nowIndex(in: $0.departures, now: now) } ?? false
        return HourRail(
            range: index.rail,
            ticks: selected?.departures.map(\.serviceMinute) ?? [],
            ticksKey: "\(day.rawValue)-\(selected?.id ?? 0)",
            dimBefore: isToday ? now : nil,
            thumb: thumb,
            now: now,
            showsNow: !isToday || leftNow,
            color: color,
            onScrub: { scrub(to: $0, columns: columns) },
            onScrubEnd: { endScrub(at: $0, columns: columns) },
            onTap: { jumpAll(to: $0, columns: columns) },
            onNow: backToNow,
            onStep: { step in
                let hour = TimetableAnchor.wholeHour(from: thumb ?? now, step: step)
                let bounds = index.rail.minutes
                jumpAll(to: min(max(hour, bounds.lowerBound), bounds.upperBound), columns: columns)
            }
        )
    }

    private func columns(now: Int, today: ServiceDay) -> [DepartureDrums.Column] {
        let fallingBack = directions.count == 1
        return directions.map { direction in
            let departures = index.departures(on: day, direction: direction.id, fallingBack: fallingBack)
            let todays = index.departures(on: today, direction: direction.id, fallingBack: fallingBack)
            let todayNext = TimetableAnchor.nextIndex(in: todays, now: now).map { todays[$0].serviceMinute }
            return DepartureDrums.Column(
                direction: direction,
                departures: departures,
                resting: TimetableAnchor.restingIndex(
                    in: departures,
                    anchor: anchors[direction.id],
                    isToday: day == today,
                    now: now,
                    todayNext: todayNext
                )
            )
        }
    }

    /// Both drums follow the finger. Each anchor moves to its drum's resolved
    /// departure, so the binding changes once per departure crossed, not per point.
    private func scrub(to minute: Int, columns: [DepartureDrums.Column]) {
        var moved = anchors
        for column in columns {
            if let landing = TimetableAnchor.landingIndex(in: column.departures, anchor: minute) {
                moved[column.id] = column.departures[landing].serviceMinute
            }
        }
        write(moved, jump: .instant)
    }

    /// A drum with nothing to land on keeps the finger's time for other days.
    private func endScrub(at minute: Int, columns: [DepartureDrums.Column]) {
        var moved = anchors
        for column in columns where column.departures.isEmpty {
            moved[column.id] = minute
        }
        write(moved, jump: .instant)
    }

    private func jumpAll(to minute: Int, columns: [DepartureDrums.Column]) {
        var moved = anchors
        for column in columns {
            moved[column.id] = minute
        }
        write(moved, jump: .spring)
    }

    private func backToNow() {
        write([:], jump: .spring)
        day = .current
    }

    private func write(_ moved: [Int: Int], jump newJump: DrumJump? = nil) {
        if let newJump, newJump != jump {
            jump = newJump
        }
        if moved != anchors {
            anchors = moved
        }
    }
}

/// The parsed timetable, rebuilt only when the schedule changes. A reference
/// held in `@State`, so reading it in `body` never invalidates anything.
private final class TimetableIndexCache {
    private var schedule: [PlainSchedule]?
    private var index = TimetableIndex([])

    func index(for schedule: [PlainSchedule]) -> TimetableIndex {
        if schedule != self.schedule {
            self.schedule = schedule
            index = TimetableIndex(schedule)
        }
        return index
    }
}
