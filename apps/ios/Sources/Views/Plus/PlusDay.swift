import SwiftUI

/// Every Busu+ date (the gift's last day, a renewal, an end) in the reader's
/// language and in Cluj time, the day and month kept on one line:
/// "8 March", "March 8", "8 martie".
struct PlusDayFormat: FormatStyle {
    enum Month: Codable, Hashable {
        case wide, abbreviated
    }

    var month = Month.wide
    var locale = Locale.autoupdatingCurrent

    func format(_ date: Date) -> String {
        let style = Date.FormatStyle(locale: locale, timeZone: City.timeZone)
            .day()
            .month(month == .wide ? .wide : .abbreviated)
        return style.format(date).replacingOccurrences(of: " ", with: "\u{00A0}")
    }

    /// `Text(_:format:)` passes the view's locale through here.
    func locale(_ locale: Locale) -> Self {
        var format = self
        format.locale = locale
        return format
    }
}

extension Plus {
    /// A Busu+ date as text in the view's language, for messages that name it.
    static func day(_ date: Date, month: PlusDayFormat.Month = .wide) -> Text {
        Text(date, format: PlusDayFormat(month: month))
    }
}
