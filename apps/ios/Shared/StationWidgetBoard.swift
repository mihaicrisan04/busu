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
                        StationWhen(row: row)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .invalidatableContent()
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

/// When a row's bus comes: live minutes with a live mark, "~22:58" for an
/// aging estimate, or the scheduled time in grey.
private struct StationWhen: View {
    let row: StationCountdown.Row

    var body: some View {
        Group {
            switch row.when {
            case let .minutes(minutes):
                HStack(spacing: 3) {
                    Text(minutes > 0 ? "\(minutes) min" : "now")
                        .contentTransition(.numericText(value: Double(minutes)))
                    LiveMark(routeType: row.routeType)
                }
            case let .estimated(date):
                Text(verbatim: "~\(StationCountdown.clock(date))")
            case let .scheduled(date):
                Text(verbatim: StationCountdown.clock(date))
                    .foregroundStyle(.secondary)
            }
        }
        .font(.system(size: 15, weight: .bold, design: .rounded).monospacedDigit())
        .lineLimit(1)
    }
}
