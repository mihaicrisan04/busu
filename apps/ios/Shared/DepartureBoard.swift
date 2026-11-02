import Foundation

/// What one widget column shows at a moment: the bus that just left, then the
/// ones still to come. A bus stays "next" through its own minute. After the
/// day's last bus the column shows the next service day's first departures; on a
/// day the terminal has none, it stays empty.
struct DepartureBoard: Equatable {
    let departed: Departure?
    let upcoming: [Departure]

    /// `rows` is the room the column has, the departed row included.
    init(terminal: WidgetTimetable.Terminal, at date: Date, rows: Int, calendar: Calendar = .current) {
        let now = Self.minutesOfDay(date, calendar)
        let today = terminal.departures(on: .on(date, calendar: calendar))
        departed = today.last { $0.minutesOfDay < now }
        let room = max(rows - (departed == nil ? 0 : 1), 0)
        let remaining = today.filter { $0.minutesOfDay >= now }
        if !remaining.isEmpty || today.isEmpty {
            upcoming = Array(remaining.prefix(room))
        } else {
            let tomorrow = calendar.date(byAdding: .day, value: 1, to: date) ?? date
            upcoming = Array(terminal.departures(on: .on(tomorrow, calendar: calendar)).prefix(room))
        }
    }

    /// Every moment in `(start, end]` the board changes: a minute after each
    /// departure (it moves to "departed"), and each midnight (new service day).
    static func changes(
        for terminal: WidgetTimetable.Terminal,
        from start: Date,
        to end: Date,
        calendar: Calendar = .current
    ) -> [Date] {
        var dates: [Date] = []
        var day = calendar.startOfDay(for: start)
        while day <= end {
            dates.append(day)
            for departure in terminal.departures(on: .on(day, calendar: calendar)) {
                if let date = calendar.date(byAdding: .minute, value: departure.minutesOfDay + 1, to: day) {
                    dates.append(date)
                }
            }
            guard let next = calendar.date(byAdding: .day, value: 1, to: day) else { break }
            day = next
        }
        return dates.filter { $0 > start && $0 <= end }
    }

    private static func minutesOfDay(_ date: Date, _ calendar: Calendar) -> Int {
        let parts = calendar.dateComponents([.hour, .minute], from: date)
        return (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
    }
}
