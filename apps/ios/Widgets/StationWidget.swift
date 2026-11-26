import SwiftUI
import WidgetKit

/// One station: the next bus of up to three lines, counting down.
struct StationWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: "StationWidget", intent: StationWidgetIntent.self, provider: StationProvider()
        ) { StationWidgetView(entry: $0) }
            .configurationDisplayName("Station")
            .description("The next buses at the station you pick.")
            .supportedFamilies([.systemMedium])
    }
}

struct StationEntry: TimelineEntry {
    let date: Date
    /// Nil until a station is picked.
    let station: String?
    let rows: [StationCountdown.Row]
}

/// Fetches the station's arrivals on every reload and counts them down one
/// entry per minute. ETAs drift, so it asks for a fresh fetch after five minutes.
struct StationProvider: AppIntentTimelineProvider {
    private static let reload: TimeInterval = 5 * 60
    /// The backend fetches live vehicles only while some client is active: one
    /// sync tick (20 s) after a heartbeat, the first fresh list is in.
    private static let syncTick: Duration = .seconds(21)

    private struct Arrival: Decodable {
        let routeShortName: String
        let routeType: Int
        let etaMinutes: Int
    }

    func placeholder(in _: Context) -> StationEntry {
        StationEntry(date: Date(), station: "Unirii", rows: [
            .init(line: "25", routeType: 3, minutes: 2),
            .init(line: "35", routeType: 3, minutes: 6),
            .init(line: "101", routeType: 0, minutes: 9)
        ])
    }

    func snapshot(for configuration: StationWidgetIntent, in context: Context) async -> StationEntry {
        if context.isPreview, configuration.station == nil {
            return placeholder(in: context)
        }
        return await timeline(for: configuration, in: context).entries[0]
    }

    func timeline(for configuration: StationWidgetIntent, in _: Context) async -> Timeline<StationEntry> {
        guard let station = configuration.station else {
            return Timeline(entries: [StationEntry(date: Date(), station: nil, rows: [])], policy: .never)
        }
        let arrivals = await fetch(stopId: station.id)
        let now = Date()
        let entries = StationCountdown.entryDates(arrivals, from: now).map {
            StationEntry(date: $0, station: station.name, rows: StationCountdown.rows(arrivals, at: $0))
        }
        return Timeline(entries: entries, policy: .after(now.addingTimeInterval(Self.reload)))
    }

    /// While idle the backend still serves positions up to five minutes old, so
    /// every fetch wakes it first and reads the list one sync tick later.
    private func fetch(stopId: Int) async -> [StationCountdown.Arrival] {
        _ = try? await ConvexHTTP.call(.mutation, "activity:heartbeat", as: String.self)
        try? await Task.sleep(for: Self.syncTick)
        let arrivals = await query(stopId: stopId)
        let fetchedAt = Date()
        return (arrivals ?? []).map {
            let arrival = fetchedAt.addingTimeInterval(Double($0.etaMinutes) * 60)
            return .init(line: $0.routeShortName, routeType: $0.routeType, arrival: arrival)
        }
    }

    private func query(stopId: Int) async -> [Arrival]? {
        try? await ConvexHTTP.call(.query, "queries:stopArrivals", args: ["stopId": Double(stopId)], as: [Arrival].self)
    }
}

struct StationWidgetView: View {
    let entry: StationEntry

    var body: some View {
        content
            .containerBackground(.background, for: .widget)
    }

    @ViewBuilder
    private var content: some View {
        if let station = entry.station {
            VStack(alignment: .leading, spacing: 0) {
                Text(verbatim: station)
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .lineLimit(1)
                Spacer(minLength: 8)
                HStack(alignment: .bottom, spacing: 12) {
                    if entry.rows.isEmpty {
                        Text(verbatim: "—")
                            .font(.system(size: 28, weight: .heavy, design: .rounded))
                            .foregroundStyle(.tertiary)
                    }
                    ForEach(entry.rows, id: \.line) { row in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(verbatim: row.line)
                                .font(.system(size: 28, weight: .heavy, design: .rounded))
                                .foregroundStyle(Color(TransitPalette.color(
                                    .forLine(routeType: row.routeType, shortName: row.line), tone: .purple
                                )))
                                .lineLimit(1)
                                .minimumScaleFactor(0.6)
                            minutes(row.minutes)
                                .font(.system(size: 15, weight: .bold, design: .rounded).monospacedDigit())
                                .contentTransition(.numericText(value: Double(row.minutes)))
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        } else {
            VStack(spacing: 4) {
                Text("Choose a station")
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                Text("Touch and hold the widget, then Edit Widget.")
                    .font(.system(size: 11, weight: .bold, design: .rounded))
                    .foregroundStyle(.secondary)
            }
            .multilineTextAlignment(.center)
        }
    }

    @ViewBuilder
    private func minutes(_ minutes: Int) -> some View {
        if minutes > 0 {
            Text("\(minutes) min")
        } else {
            Text("now")
        }
    }
}
