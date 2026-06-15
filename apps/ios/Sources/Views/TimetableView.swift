import SwiftUI

/// Full day timetable for a line + direction — an old-school printed-style table:
/// a native segmented day switcher (Mon–Fri / Sat / Sun) over a bordered grid with
/// a shaded hour column on the left and that hour's minutes on the right. Not
/// internally scrollable — it lays out inline and grows the page. Today's tab
/// starts at the last passed departure and highlights the next one.
struct TimetableView: View {
    let schedule: [PlainSchedule]
    let directionId: Int
    let shortName: String
    let routeType: Int
    let color: Color

    @State private var day: ServiceDay = .current

    private func row(_ day: ServiceDay) -> PlainSchedule? {
        schedule.first { $0.serviceDay == day.rawValue }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.card) {
            VStack(alignment: .leading, spacing: DS.Space.xs) {
                Text("Timetable")
                    .dsSectionTitle()
                LeadInSubtitle {
                    Text("The next")
                    LineChip(shortName: shortName, color: color, routeType: routeType)
                    Text("leaves at:")
                }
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
        TimelineView(.everyMinute) { context in
            let isToday = day == .current
            let now = context.date.minutesOfDay
            let trimmed = trim(departures, isToday: isToday, now: now)
            let nextId = isToday ? trimmed.first(where: { $0.minutesOfDay >= now })?.id : nil
            let byHour = Dictionary(grouping: trimmed, by: \.hour).sorted { $0.key < $1.key }

            VStack(spacing: 0) {
                ForEach(Array(byHour.enumerated()), id: \.element.key) { index, group in
                    if index > 0 {
                        Rectangle().fill(Color.cardBorder).frame(height: 1)
                    }
                    hourRow(
                        hour: group.key,
                        minutes: group.value,
                        isToday: isToday,
                        now: now,
                        nextId: nextId
                    )
                }
            }
            .background(Color.cardInterior)
            .clipShape(RoundedRectangle(cornerRadius: DS.Radii.card))
            .overlay(
                RoundedRectangle(cornerRadius: DS.Radii.card)
                    .strokeBorder(Color.cardBorder, lineWidth: 1)
            )
        }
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
            .padding(.vertical, isNext ? 3 : 0)
            .background {
                if isNext { Capsule().fill(color) }
            }
    }

    /// Today: keep the last passed departure + everything after (don't show the
    /// whole morning). Other days: the full list.
    private func trim(_ departures: [Departure], isToday: Bool, now: Int) -> [Departure] {
        guard isToday, let firstUpcoming = departures.firstIndex(where: { $0.minutesOfDay >= now })
        else { return departures }
        return Array(departures[max(firstUpcoming - 1, 0)...])
    }

    private func emptyState(_ text: String) -> some View {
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
