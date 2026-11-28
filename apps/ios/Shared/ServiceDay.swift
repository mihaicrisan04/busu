import Foundation

/// CTP service days — the three timetable tabs. Raw values match the scraped
/// `schedules.serviceDay` ("lv"/"s"/"d"). Ordered Mon–Fri < Saturday < Sunday,
/// the way the tabs read and the timetable's drums spin.
enum ServiceDay: String, CaseIterable, Identifiable, Comparable {
    case weekday = "lv"
    case saturday = "s"
    case sunday = "d"

    var id: String {
        rawValue
    }

    static func < (lhs: ServiceDay, rhs: ServiceDay) -> Bool {
        lhs.order < rhs.order
    }

    private var order: Int {
        switch self {
        case .weekday: 0
        case .saturday: 1
        case .sunday: 2
        }
    }

    var shortLabel: String {
        switch self {
        case .weekday: String(localized: "Mon–Fri")
        case .saturday: String(localized: "Sat")
        case .sunday: String(localized: "Sun")
        }
    }

    /// Today's service day in the device calendar. (CTP runs the Sunday schedule
    /// on public holidays, but the CSVs don't encode holidays — out of scope.)
    static var current: ServiceDay {
        on(Date())
    }

    static func on(_ date: Date, calendar: Calendar = .current) -> ServiceDay {
        switch calendar.component(.weekday, from: date) {
        case 1: .sunday // Calendar weekday: 1 = Sunday
        case 7: .saturday // 7 = Saturday
        default: .weekday
        }
    }
}

/// One "HH:MM" departure, parsed for hour-grouping and past/future comparison.
/// Hours may exceed 23 for after-midnight runs; comparisons still hold.
struct Departure: Identifiable, Hashable {
    let hour: Int
    let minute: Int

    var id: Int {
        minutesOfDay
    }

    var minutesOfDay: Int {
        hour * 60 + minute
    }

    var text: String {
        Self.clock(minutesOfDay)
    }

    /// "HH:MM" for minutes since midnight.
    static func clock(_ minutesOfDay: Int) -> String {
        String(format: "%02d:%02d", minutesOfDay / 60, minutesOfDay % 60)
    }

    /// Tolerates scrambled cached cells from an old scraper bug (e.g. "15:5200",
    /// two source cells merged): only the leading two minute digits count, and
    /// out-of-range values are dropped rather than rendered.
    init?(_ raw: String) {
        let parts = raw.split(separator: ":")
        guard parts.count >= 2,
              let hour = Int(parts[0]), let minute = Int(parts[1].prefix(2)),
              (0 ... 23).contains(hour), (0 ... 59).contains(minute)
        else { return nil }
        self.hour = hour
        self.minute = minute
    }
}

extension [String] {
    /// Parse + sort raw "HH:MM" strings into `Departure`s.
    var departures: [Departure] {
        compactMap(Departure.init).sorted { $0.minutesOfDay < $1.minutesOfDay }
    }
}
