import SwiftUI

/// The Schedules board's big countdown: the minutes, with their unit beneath
/// under an hour, rolling as they change.
struct BoardCountdown: View {
    let minutes: Int
    let color: Color
    /// Worked out from an estimated pass: "~5", read as "about 5".
    var approximate = false

    var body: some View {
        let parts = Countdown.parts(minutes)
        VStack(alignment: .trailing, spacing: -2) {
            TimeText(parts.value, approximate: approximate)
                .font(.system(size: 40, weight: .heavy, design: .rounded))
                .foregroundStyle(color)
                .contentTransition(.numericText(value: Double(minutes)))
            if let unit = parts.unit {
                Text(unit)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(color.opacity(0.7))
            }
        }
        .monospacedDigit()
        .animation(DS.Motion.snappy, value: minutes)
    }
}
