import SwiftUI

/// The station widget's face: the station, when it was last updated and an
/// accessory (the widget's refresh button), then up to three lines in columns.
/// Shared so the app's state gallery draws every state too.
struct StationWidgetBoard<Accessory: View>: View {
    let name: String
    let rows: [StationCountdown.Row]
    let updatedAt: Date?
    @ViewBuilder let accessory: Accessory

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(verbatim: name)
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .lineLimit(1)
                Spacer(minLength: 4)
                if let updatedAt {
                    Text("Updated at \(StationCountdown.clock(updatedAt))")
                        .font(.system(size: 11, weight: .bold, design: .rounded))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                accessory
            }
            Spacer(minLength: 8)
            HStack(alignment: .bottom, spacing: 12) {
                if rows.isEmpty {
                    Text(verbatim: "—")
                        .font(.system(size: 28, weight: .heavy, design: .rounded))
                        .foregroundStyle(.tertiary)
                }
                ForEach(rows, id: \.line) { row in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(verbatim: row.line)
                            .font(.system(size: 28, weight: .heavy, design: .rounded))
                            .foregroundStyle(Color(TransitPalette.color(forRouteType: row.routeType, tone: .purple)))
                            .lineLimit(1)
                            .minimumScaleFactor(0.6)
                        HStack(spacing: 3) {
                            WhenText(when: row.when)
                            if row.when.isLive {
                                LiveMark(routeType: row.routeType)
                            }
                        }
                        .font(.system(size: 15, weight: .bold, design: .rounded))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .invalidatableContent()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

/// When a row's bus comes: minutes ("now" at zero), a system countdown that
/// stops at zero, "~22:58" for an aging estimate, or the scheduled time in grey.
struct WhenText: View {
    let when: StationCountdown.When

    var body: some View {
        Group {
            switch when {
            case let .minutes(minutes):
                Text(minutes > 0 ? "\(minutes) min" : "now")
                    .contentTransition(.numericText(value: Double(minutes)))
            case let .countdown(arrival):
                countdown(to: arrival)
            case let .estimated(date):
                Text(verbatim: "~\(StationCountdown.clock(date))")
            case let .scheduled(date):
                Text(verbatim: StationCountdown.clock(date))
                    .foregroundStyle(.secondary)
            }
        }
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.6)
    }

    /// Rounded like `StationCountdown.minutes`: zero from 30 s before the bus is due.
    private func countdown(to arrival: Date) -> some View {
        let now = Date.now
        return Text(.currentDate, format: SystemFormatStyle.Timer(
            countingDownIn: now ..< max(now, arrival.addingTimeInterval(30)),
            showsHours: false,
            maxFieldCount: 1,
            maxPrecision: .seconds(60)
        ))
        .contentTransition(.numericText())
    }
}
