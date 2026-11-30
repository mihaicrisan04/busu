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

    /// The service day running now in Cluj (`ServiceClock`): past midnight
    /// it is still the evening's. (CTP runs the Sunday schedule on public holidays,
    /// but the CSVs don't encode holidays — out of scope.)
    static var current: ServiceDay {
        ServiceClock.now.day
    }

    /// The service day that starts at 03:00 on `date`'s calendar day in `calendar`.
    init(startingOn date: Date, calendar: Calendar = CityClock.calendar) {
        switch calendar.component(.weekday, from: date) {
        case 1: self = .sunday // Calendar weekday: 1 = Sunday
        case 7: self = .saturday // 7 = Saturday
        default: self = .weekday
        }
    }
}

/// Where a moment sits in CTP's timetable. A service day runs 03:00 → 03:00:
/// at 00:20 on Tuesday it is still Monday's, 1460 minutes in, so Monday
/// night's 00:35 is next, not Tuesday's first bus. Mirrors the backend's
/// `serviceClock` (convex/timetable.ts), on Cluj's clock whatever the
/// phone's time zone. Timetable code reads "now" only through here; live
/// ETAs keep the wall clock.
struct ServiceClock: Equatable {
    static let dayStartMinutes = 3 * 60
    static let minutesPerDay = 24 * 60
    /// The first minute past the service day: 03:00 the next morning.
    static let dayEndMinutes = dayStartMinutes + minutesPerDay

    let day: ServiceDay
    /// Minutes since midnight of the calendar day the service day started on.
    let minute: Int
    /// Midnight of the calendar day the service day started on.
    let start: Date

    init(_ date: Date, calendar: Calendar = CityClock.calendar) {
        let parts = calendar.dateComponents([.hour, .minute], from: date)
        let clock = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
        let nightAfter = clock < Self.dayStartMinutes
        let midnight = calendar.startOfDay(for: date)
        start = nightAfter ? calendar.date(byAdding: .day, value: -1, to: midnight) ?? midnight : midnight
        day = ServiceDay(startingOn: start, calendar: calendar)
        minute = nightAfter ? clock + Self.minutesPerDay : clock
    }

    static var now: ServiceClock {
        ServiceClock(Date())
    }

    /// The service day after this one.
    func next(calendar: Calendar = CityClock.calendar) -> ServiceClock {
        let tomorrow = calendar.date(byAdding: .day, value: 1, to: start) ?? start
        return ServiceClock(Self.date(at: Self.dayStartMinutes, from: tomorrow, calendar: calendar), calendar: calendar)
    }

    /// The moment `serviceMinute` falls on in this service day.
    func date(at serviceMinute: Int, calendar: Calendar = CityClock.calendar) -> Date {
        Self.date(at: serviceMinute, from: start, calendar: calendar)
    }

    private static func date(at serviceMinute: Int, from start: Date, calendar: Calendar) -> Date {
        let day = calendar.date(byAdding: .day, value: serviceMinute / minutesPerDay, to: start) ?? start
        let clock = serviceMinute % minutesPerDay
        return calendar.date(bySettingHour: clock / 60, minute: clock % 60, second: 0, of: day) ?? day
    }
}

/// One "HH:MM" departure, placed in its service day: runs before 03:00 belong
/// to the night after, so 00:05 counts as 24:05 and sorts after 23:30.
struct Departure: Identifiable, Hashable {
    /// Minutes into the service day, as `ServiceClock.minute`: 1445 for 00:05.
    let serviceMinute: Int

    var id: Int {
        serviceMinute
    }

    var minute: Int {
        serviceMinute % 60
    }

    var text: String {
        Self.clock(serviceMinute)
    }

    /// "HH:MM" for a service minute: 1445 reads "00:05".
    static func clock(_ serviceMinute: Int) -> String {
        String(format: "%02d:%02d", serviceMinute / 60 % 24, serviceMinute % 60)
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
        let clock = hour * 60 + minute
        serviceMinute = clock < ServiceClock.dayStartMinutes ? clock + ServiceClock.minutesPerDay : clock
    }
}

extension [String] {
    /// Parse raw "HH:MM" strings into `Departure`s, in service-day order.
    var departures: [Departure] {
        compactMap(Departure.init).sorted { $0.serviceMinute < $1.serviceMinute }
    }
}
