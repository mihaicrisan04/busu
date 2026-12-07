import SwiftUI

/// The line's timetable: a title row carrying the line's actions and the
/// native day switcher (Mon–Fri / Sat / Sun) driving a drum per direction.
/// Debug builds can bring back the hour rail under them, which shows the whole
/// day, jumps the drums to any hour and carries a Now chip. The drums keep the
/// time of day across days (`TimetableAnchor`).
///
/// Not internally scrollable — it lays out inline and grows the page. The
/// title row always renders; a line with no published timetable gets a calm
/// note in its place.
struct TimetableView: View {
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let directionId: Int
    /// The directions the drums offer, in column order — just the bus's own
    /// for a live bus.
    let directions: [TimetableDirection]
    let shortName: String
    let color: Color
    /// Owned by the sheet so the picked day survives a direction flip.
    @Binding var day: ServiceDay
    /// Each direction's anchor minute: where its drum rests on
    /// any day. A missing entry follows now. Owned by the sheet; nil keeps
    /// them here (the state gallery).
    var anchors: Binding<[Int: Int]>?
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    /// The swap button, a drum and the sheet's title menu all pick the
    /// direction through here.
    var onSelectDirection: (Int) -> Void = { _ in }
    @State private var localAnchors: [Int: Int] = [:]
    @State private var indexCache = TimetableIndexCache()

    private var hasNoTimetable: Bool {
        schedule.isEmpty && !isLoading
    }

    private var otherDirection: Int? {
        directions.first { $0.id != directionId }?.id
    }

    /// Room under the rail's hour labels before the next section, as in Paper.
    private static let bottom = DS.Space.xl

    var body: some View {
        let _: Void = RenderProbe.hit("TimetableView")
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
                .padding(.bottom, Self.bottom)
            } else {
                loading
                    .padding(.bottom, Self.bottom)
            }
        }
        .animation(Skeleton.crossfade, value: schedule.isEmpty)
    }

    /// The switcher, drums and rail in blocks, laid out where they'll land.
    private var loading: some View {
        VStack(spacing: DS.Space.l) {
            SkeletonBlock(cornerRadius: 9)
                .frame(height: 32)
            DepartureWheelSkeleton(columns: max(directions.count, 1))
            if showsHourRail {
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

    /// Lines without a scraped timetable (school, metropolitan, a few urban
    /// ones) still run live — say so instead of leaving the section blank.
    private var noTimetable: some View {
        StatusView.noTimetable
    }
}

/// The timetable under the title row: the day switcher, a drum per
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
        let showsRail = showsHourRail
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

/// The hour rail under the wheels. Release never shows it: too much sliding at
/// once. Debug builds turn it on in Settings → Developer.
@MainActor private var showsHourRail: Bool {
    #if DEBUG
        DebugOverrides.shared.showsHourRail
    #else
        false
    #endif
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
