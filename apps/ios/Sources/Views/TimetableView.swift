import SwiftUI

/// Full day timetable for a line + direction: day tabs (Mon–Fri / Sat / Sun) over
/// an hour-grouped grid (hour on the left, that hour's minutes wrapping on the
/// right). Deliberately **not** internally scrollable — it lays out inline and
/// grows the page, since the timetable is core information. Today's tab starts at
/// the last passed departure and highlights the next one.
struct TimetableView: View {
    let schedule: [PlainSchedule]
    let directionId: Int
    let color: Color

    @State private var day: ServiceDay = .current

    private func row(_ day: ServiceDay) -> PlainSchedule? {
        schedule.first { $0.serviceDay == day.rawValue }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.card) {
            Text("Timetable").font(.headline)
            dayPicker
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
                grid(departures)
            }
        } else {
            emptyState("No service on \(day.shortLabel)")
        }
    }

    private var dayPicker: some View {
        HStack(spacing: DS.Space.s) {
            ForEach(ServiceDay.allCases) { day in
                let selected = self.day == day
                Button {
                    withAnimation(.snappy) { self.day = day }
                } label: {
                    Text(day.shortLabel)
                        .font(.subheadline.weight(selected ? .bold : .medium))
                        .foregroundStyle(selected ? .white : .secondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background {
                            if selected { Capsule().fill(color) }
                        }
                }
                .buttonStyle(.plain)
            }
        }
    }

    private func grid(_ departures: [Departure]) -> some View {
        let isToday = day == .current
        let now = Date().minutesOfDay
        let trimmed = trim(departures, isToday: isToday, now: now)
        let nextId = isToday ? trimmed.first(where: { $0.minutesOfDay >= now })?.id : nil
        let byHour = Dictionary(grouping: trimmed, by: \.hour).sorted { $0.key < $1.key }

        return VStack(alignment: .leading, spacing: DS.Space.m) {
            ForEach(byHour, id: \.key) { hour, minutes in
                HStack(alignment: .top, spacing: DS.Space.m) {
                    Text(String(format: "%02d", hour))
                        .font(.title3.weight(.heavy))
                        .monospacedDigit()
                        .foregroundStyle(.secondary)
                        .frame(width: 34, alignment: .leading)
                    FlowLayout(spacing: DS.Space.m) {
                        ForEach(minutes) { departure in
                            minute(
                                departure,
                                isPast: isToday && departure.minutesOfDay < now,
                                isNext: departure.id == nextId
                            )
                        }
                    }
                }
            }
        }
    }

    private func minute(_ departure: Departure, isPast: Bool, isNext: Bool) -> some View {
        Text(String(format: "%02d", departure.minute))
            .font(.callout.weight(isNext ? .heavy : .regular))
            .monospacedDigit()
            .foregroundStyle(isNext ? .white : .primary)
            .opacity(isPast ? 0.35 : 1)
            .padding(.horizontal, isNext ? 8 : 0)
            .padding(.vertical, isNext ? 4 : 0)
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
