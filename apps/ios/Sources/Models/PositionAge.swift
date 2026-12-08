import Foundation

/// How old a bus's position is, as its marker shows it: "8s", then "1m" from a minute on.
enum PositionAge {
    /// Whole seconds since the fix. A device clock running ahead of the feed reads 0, not a negative age.
    static func seconds(since fix: Date, now: Date) -> Int {
        max(0, Int(now.timeIntervalSince(fix)))
    }

    static func text(seconds: Int) -> String {
        seconds < 60 ? "\(seconds)s" : "\(seconds / 60)m"
    }

    /// Spelled out for VoiceOver: "8 seconds", "2 minutes".
    static func spoken(seconds: Int) -> String {
        let unit: Duration.UnitsFormatStyle.Unit = seconds < 60 ? .seconds : .minutes
        return Duration.seconds(seconds).formatted(.units(allowed: [unit], width: .wide, fractionalPart: .hide(rounded: .down)))
    }
}
