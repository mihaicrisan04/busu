import SwiftUI

/// The line's timetable: a title row carrying the line's actions, today's
/// departure wheel for every direction, then a native segmented day switcher
/// (Mon–Fri / Sat / Sun) over an old-school printed-style grid for the selected
/// direction — a shaded hour column on the left and that hour's minutes on the
/// right. Not internally scrollable — it lays out inline and grows the page.
/// Today's tab shows the full day: passed departures dimmed, the next one
/// highlighted. The title row always renders; a line with no published
/// timetable gets a calm note in place of the wheel, switcher and grid.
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
    /// Live scroll position from the host sheet — drives the sticky column
    /// header. Nil (previews, other hosts) renders the header in place.
    var scrollMetrics: ScrollMetrics?
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    /// The swap button, a wheel column and the sheet's title menu all pick the
    /// direction through here.
    var onSelectDirection: (Int) -> Void = { _ in }
    /// "View on map", when the host can show it.
    var onShowMap: (() -> Void)?
    /// Every minute sits in the same fixed cell — wide enough for the next-departure
    /// pill — so the minutes line up in columns down the table and the pill never
    /// reaches into a neighbour.
    @ScaledMetric(relativeTo: .callout) private var minuteCellWidth: CGFloat = 32
    @ScaledMetric(relativeTo: .headline) private var actionGlyph: CGFloat = 20
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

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
            if let onShowMap {
                actionButton("View on map", action: onShowMap) {
                    Image(systemName: "map.fill")
                }
            }
            actionButton(isFavorite ? "Remove favourite" : "Add favourite", action: onToggleFavorite) {
                FavoriteStarGlyph(isFavorite: isFavorite, outline: color)
            }
            .sensoryFeedback(.selection, trigger: isFavorite)
            .animation(DS.Motion.snappy, value: isFavorite)
        }
    }

    private func actionButton(
        _ label: LocalizedStringKey,
        action: @escaping () -> Void,
        @ViewBuilder label glyph: () -> some View
    ) -> some View {
        Button(action: action) {
            glyph()
                .foregroundStyle(color)
                .frame(width: actionGlyph, height: actionGlyph)
        }
        // neutral grey circles, like the sheet's close button: the glyphs carry
        // the line colour, and the favourite's yellow never sits on it
        .buttonStyle(.bordered)
        .buttonBorderShape(.circle)
        .tint(Color(.systemGray))
        .font(.headline)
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
        // TimelineView closure so the minute tick doesn't regroup the whole day
        let byHour = Dictionary(grouping: departures, by: \.hour).sorted { $0.key < $1.key }
        return TimelineView(.everyMinute) { context in
            let isToday = day == .current
            let now = context.date.minutesOfDay
            let nextId = isToday ? departures.first(where: { $0.minutesOfDay >= now })?.id : nil

            VStack(spacing: 0) {
                // layout placeholder — the real header floats in the overlay so
                // it can stick to the viewport top while the rows scroll under
                Color.clear.frame(height: headerHeight)
                ForEach(byHour, id: \.key) { group in
                    hairline
                    hourRow(
                        hour: group.key,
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
                        isPast: isToday && departure.minutesOfDay < now,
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
            .foregroundStyle(isNext ? AnyShapeStyle(.white) : isPast ? AnyShapeStyle(.tertiary) : AnyShapeStyle(.primary))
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
