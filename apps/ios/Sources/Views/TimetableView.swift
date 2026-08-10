import SwiftUI

/// Full day timetable for a line + direction — an old-school printed-style table:
/// a native segmented day switcher (Mon–Fri / Sat / Sun) over a bordered grid with
/// a shaded hour column on the left and that hour's minutes on the right. Not
/// internally scrollable — it lays out inline and grows the page. Today's tab
/// shows the full day: passed departures dimmed, the next one highlighted.
struct TimetableView: View {
    let schedule: [PlainSchedule]
    let directionId: Int
    let shortName: String
    let routeType: Int
    let color: Color
    /// Owned by the sheet so the picked day survives a direction flip (the flip
    /// rebuilds this view's identity).
    @Binding var day: ServiceDay
    var origin: String?
    var destination: String?
    var onSwapDirection: (() -> Void)?
    /// Host scroll context for the sticky column header: the named coordinate
    /// space of the enclosing ScrollView, and how far its viewport top sits from
    /// the scroll frame (the nav-bar inset the header should stick below).
    var scrollSpace: String?
    var stickyTopInset: CGFloat = 0

    /// Scroll-anchor id for an hour row — the host's "Next bus" button targets
    /// the row holding the next departure.
    static func hourAnchor(_ hour: Int) -> String {
        "timetable-hour-\(hour)"
    }

    private func row(_ day: ServiceDay) -> PlainSchedule? {
        schedule.first { $0.serviceDay == day.rawValue }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.card) {
            VStack(alignment: .leading, spacing: DS.Space.xs) {
                HStack {
                    Text("Timetable")
                        .dsSectionTitle()
                    Spacer()
                    if let onSwapDirection {
                        SwapDirectionButton(color: color, action: onSwapDirection)
                    }
                }
                leadIn
            }
            Picker("Service day", selection: $day) {
                ForEach(ServiceDay.allCases) { day in
                    Text(day.shortLabel).tag(day)
                }
            }
            .pickerStyle(.segmented)
            content
        }
    }

    /// "The next ⟨line⟩ from ⟨origin⟩ to ⟨destination⟩ leaves at:" — wraps as a
    /// flowing sentence; plain words get the pills' vertical padding so mixed
    /// rows stay visually centred (`FlowLayout` top-aligns within a row).
    @ViewBuilder
    private var leadIn: some View {
        if let origin, let destination {
            FlowLayout(spacing: 5) {
                word("The next")
                LineChip(shortName: shortName, color: color, routeType: routeType)
                word("from")
                StationPill(name: origin)
                word("to")
                StationPill(name: destination)
                word("leaves at:")
            }
        } else {
            LeadInSubtitle {
                Text("The next")
                LineChip(shortName: shortName, color: color, routeType: routeType)
                Text("leaves at:")
            }
        }
    }

    private func word(_ text: LocalizedStringKey) -> some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .padding(.vertical, 3)
    }

    @ViewBuilder
    private var content: some View {
        if let row = row(day) {
            let departures = row.departures(directionId: directionId)
            if departures.isEmpty {
                emptyState("No departures listed")
            } else {
                table(departures)
            }
        } else {
            emptyState("No service on \(day.shortLabel)")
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
                    Rectangle().fill(Color.cardBorder).frame(height: 1)
                    hourRow(
                        hour: group.key,
                        minutes: group.value,
                        isToday: isToday,
                        now: now,
                        nextId: nextId
                    )
                    .id(Self.hourAnchor(group.key))
                }
            }
            .background(Color.cardInterior)
            .clipShape(RoundedRectangle(cornerRadius: DS.Radii.card))
            .overlay(
                RoundedRectangle(cornerRadius: DS.Radii.card)
                    .strokeBorder(Color.cardBorder, lineWidth: 1)
            )
            .overlay(alignment: .top) { stickyHeader }
        }
    }

    private let headerHeight: CGFloat = 28

    /// HTML-style sticky header: pinned below the nav bar while the table is in
    /// view, released once the table's bottom pushes it out.
    private var stickyHeader: some View {
        GeometryReader { geo in
            let travel: CGFloat = {
                guard let scrollSpace else { return 0 }
                let minY = geo.frame(in: .named(scrollSpace)).minY
                return max(0, min(stickyTopInset - minY, geo.size.height - headerHeight))
            }()
            let stuck = travel > 0
            columnHeader
                .background(
                    Color.cardInterior,
                    in: .rect(
                        topLeadingRadius: stuck ? 0 : DS.Radii.card,
                        topTrailingRadius: stuck ? 0 : DS.Radii.card
                    )
                )
                .overlay(alignment: .bottom) {
                    Rectangle().fill(Color.cardBorder).frame(height: 1)
                }
                .offset(y: travel)
        }
    }

    /// "Hour | Minutes" legend row — the table reads as hour on the left, that
    /// hour's departure minutes on the right, which isn't obvious without it.
    private var columnHeader: some View {
        HStack(spacing: 0) {
            Text("Hour")
                .frame(width: 52)
                .frame(maxHeight: .infinity)
                .background(color.opacity(0.12))
            Rectangle().fill(Color.cardBorder).frame(width: 1)
            Text("Minutes")
                .padding(.horizontal, DS.Space.card)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .font(.caption2.weight(.semibold))
        .textCase(.uppercase)
        .foregroundStyle(.secondary)
        .frame(height: headerHeight)
        .fixedSize(horizontal: false, vertical: true)
    }

    private func hourRow(hour: Int, minutes: [Departure], isToday: Bool, now: Int, nextId: Int?) -> some View {
        HStack(spacing: 0) {
            Text(String(format: "%02d", hour))
                .font(.title3.weight(.heavy))
                .monospacedDigit()
                .foregroundStyle(color)
                .frame(width: 52)
                .frame(maxHeight: .infinity)
                .background(color.opacity(0.12))
            Rectangle().fill(Color.cardBorder).frame(width: 1)
            FlowLayout(spacing: DS.Space.m) {
                ForEach(minutes) { departure in
                    minute(
                        departure,
                        isPast: isToday && departure.minutesOfDay < now,
                        isNext: departure.id == nextId
                    )
                }
            }
            .padding(.horizontal, DS.Space.card)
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
            .foregroundStyle(isNext ? .white : .primary)
            .opacity(isPast ? 0.3 : 1)
            .padding(.horizontal, isNext ? 8 : 0)
            // equal vertical padding keeps every cell the same height, so plain
            // minutes stay centered in a row that contains the taller next-pill
            .padding(.vertical, 3)
            .background {
                if isNext {
                    Capsule().fill(color)
                }
            }
    }

    private func emptyState(_ text: LocalizedStringKey) -> some View {
        HStack(spacing: 8) {
            Image(systemName: "clock.badge.questionmark")
            Text(text)
        }
        .font(.subheadline)
        .fontDesign(.default)
        .foregroundStyle(.secondary)
        .frame(maxWidth: .infinity, alignment: .center)
        .padding(.vertical, DS.Space.l)
    }
}
