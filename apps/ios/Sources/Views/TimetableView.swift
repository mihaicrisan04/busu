import SwiftUI
import TipKit

/// The line's timetable: a title row carrying the line's actions and the
/// native day switcher (Mon–Fri / Sat / Sun) driving a drum per direction.
/// The drums keep the time of day across days (`TimetableAnchor`).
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
    /// The row's buttons are in view: a tip never points under the sheet's edge.
    @State private var areActionsOnScreen = false
    /// Read once as the timetable shows, so closing the direction tip doesn't
    /// bring the star's up in its place.
    @State private var isDirectionTipDone = false

    private var hasNoTimetable: Bool {
        schedule.isEmpty && !isLoading
    }

    private var otherDirection: Int? {
        directions.first { $0.id != directionId }?.id
    }

    /// Room under the drums before the next section, as in Paper.
    private static let bottom = DS.Space.xl

    var body: some View {
        let _: Void = RenderProbe.hit("TimetableView")
        VStack(alignment: .leading, spacing: DS.Space.card) {
            titleRow
                .padding(.horizontal)
                .zIndex(1)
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
                Self.loading(columns: directions.count)
                    .padding(.bottom, Self.bottom)
            }
        }
        .animation(Skeleton.crossfade, value: schedule.isEmpty)
    }

    static func placeholder(columns: Int) -> some View {
        VStack(alignment: .leading, spacing: DS.Space.card) {
            title {
                ForEach(0 ..< min(columns, 2), id: \.self) { _ in
                    FavoriteStarButton(isFavorite: false, color: .clear) {}
                        .hidden()
                }
            }
            .padding(.horizontal)
            loading(columns: columns)
                .padding(.bottom, bottom)
        }
        .accessibilityHidden(true)
    }

    /// The switcher and drums in blocks, laid out where they'll land.
    private static func loading(columns: Int) -> some View {
        VStack(spacing: DS.Space.l) {
            SkeletonBlock(cornerRadius: 9)
                .frame(height: 32)
            DepartureWheelSkeleton(columns: max(columns, 1))
        }
        .padding(.horizontal)
        .transition(.opacity)
    }

    private static func title(@ViewBuilder actions: () -> some View) -> some View {
        HStack(spacing: DS.Space.s) {
            Text("Timetable")
                .dsSectionTitle()
                .frame(maxWidth: .infinity, alignment: .leading)
            actions()
        }
    }

    private var titleRow: some View {
        Self.title {
            if let otherDirection {
                actionButton("Swap direction") {
                    onSelectDirection(otherDirection)
                } label: {
                    Image(systemName: "arrow.up.arrow.down")
                }
                .modifier(ActionTip(tip: areActionsOnScreen ? DirectionTip() : nil))
            }
            FavoriteStarButton(isFavorite: isFavorite, color: color, action: onToggleFavorite)
                .onScrollVisibilityChange(threshold: 0.9) { areActionsOnScreen = $0 }
                .modifier(ActionTip(tip: showsFavoriteTip ? FavoriteTip() : nil))
        }
        .onAppear {
            if case .invalidated = DirectionTip().status {
                isDirectionTipDone = true
            }
        }
    }

    /// The two buttons sit side by side, so only one of them is taught per
    /// visit: the direction first, the star on a later one.
    private var showsFavoriteTip: Bool {
        areActionsOnScreen && !isFavorite && (otherDirection == nil || isDirectionTipDone)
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

/// The timetable under the title row: the day switcher and a drum per
/// direction, or the "doesn't run" note in their place at their height. A
/// flick or a VoiceOver step moves its own drum's anchor.
private struct WheelsTimetable: View {
    let index: TimetableIndex
    let directionId: Int
    let directions: [TimetableDirection]
    let shortName: String
    let color: Color
    @Binding var day: ServiceDay
    @Binding var anchors: [Int: Int]
    let onSelectDirection: (Int) -> Void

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
                let clock = ServiceClock(AppClock.at(context.date))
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
        // the tallest "doesn't run" note the line can show sizes the area with
        // the drums, so switching to a day off never moves Stops
        return ZStack(alignment: .top) {
            ForEach(ServiceDay.allCases.filter { !index.runs(on: $0) }) { offDay in
                dayOffNote(offDay).hidden().accessibilityHidden(true)
            }
            drums(columns, dimBefore: isToday ? now : nil, isOff: isOff)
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
            color: color,
            onSelect: onSelectDirection,
            onFlick: move,
            onAdjust: move
        )
    }

    private func move(direction: Int, to minute: Int) {
        if anchors[direction] != minute {
            anchors[direction] = minute
        }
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

/// A tip on one of the title row's buttons. It points just short of the
/// button, so its arrow doesn't cover it.
private struct ActionTip<T: Tip>: ViewModifier {
    let tip: T?

    func body(content: Content) -> some View {
        content.overlay(alignment: .leading) {
            if let tip {
                Color.clear
                    .frame(width: 0, height: 0)
                    .overlay(alignment: .trailing) {
                        AnchoredTipBubble(tip: tip, tail: .trailing, width: 190)
                            .fixedSize()
                    }
                    .offset(x: -DS.Space.xs)
            }
        }
    }
}
