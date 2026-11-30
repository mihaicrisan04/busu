import Foundation

/// What one widget column shows at a moment: the bus that just left, then the
/// ones still to come. A bus stays "next" through its own minute. After the
/// service day's last bus the column shows the next service day's first
/// departures; on a day the terminal has none, it stays empty.
struct DepartureBoard: Equatable {
    let departed: Departure?
    let upcoming: [Departure]

    /// `rows` is the room the column has, the departed row included.
    init(terminal: WidgetTimetable.Terminal, at date: Date, rows: Int, calendar: Calendar = CityClock.calendar) {
        let clock = ServiceClock(date, calendar: calendar)
        let today = terminal.departures(on: clock.day)
        departed = today.last { $0.serviceMinute < clock.minute }
        let room = max(rows - (departed == nil ? 0 : 1), 0)
        let remaining = today.filter { $0.serviceMinute >= clock.minute }
        if !remaining.isEmpty || today.isEmpty {
            upcoming = Array(remaining.prefix(room))
        } else {
            upcoming = Array(terminal.departures(on: clock.next(calendar: calendar).day).prefix(room))
        }
    }

    /// Every moment in `(start, end]` the board changes: a minute after each
    /// departure (it moves to "departed"), and each 03:00 (new service day).
    static func changes(
        for terminal: WidgetTimetable.Terminal,
        from start: Date,
        to end: Date,
        calendar: Calendar = CityClock.calendar
    ) -> [Date] {
        var dates: [Date] = []
        var day = ServiceClock(start, calendar: calendar)
        while day.start <= end {
            dates.append(day.date(at: ServiceClock.dayStartMinutes, calendar: calendar))
            for departure in terminal.departures(on: day.day) {
                dates.append(day.date(at: departure.serviceMinute + 1, calendar: calendar))
            }
            day = day.next(calendar: calendar)
        }
        return dates.filter { $0 > start && $0 <= end }
    }
}
