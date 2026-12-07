import Foundation

/// Times as the city reads them: Cluj's 24-hour clock, whatever the phone's
/// time zone or 12/24-hour setting.
enum CityClock {
    static let timeZone = City.timeZone

    /// Days, hours and weekdays as Cluj counts them, wherever the phone is.
    static let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        return calendar
    }()

    /// "22:58"
    static func string(_ date: Date) -> String {
        formatter.string(from: date)
    }

    private static let formatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "HH:mm"
        formatter.timeZone = timeZone
        return formatter
    }()
}
