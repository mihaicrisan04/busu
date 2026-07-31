import Foundation

/// Countdown copy for "minutes until departure": under an hour the number and
/// its unit render separately ("38" + "minutes"); from an hour up the value
/// carries the unit inline ("2h05") and there is no unit line.
enum Countdown {
    static func parts(_ minutes: Int) -> (value: String, unit: String?) {
        guard minutes < 60 else {
            return (String(format: "%dh%02d", minutes / 60, minutes % 60), nil)
        }
        let unit = minutes == 1 ? String(localized: "minute") : String(localized: "minutes")
        return ("\(minutes)", unit)
    }
}
