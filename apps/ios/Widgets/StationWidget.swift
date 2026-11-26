import AppIntents
import SwiftUI
import WidgetKit

/// One station: the next bus of up to three lines (medium) or up to seven with
/// where each goes and the two buses after (large), live while it can be
/// trusted and from the timetable otherwise. Starred lines lead.
struct StationWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: "StationWidget", intent: StationWidgetIntent.self, provider: StationProvider()
        ) { StationWidgetView(entry: $0) }
            .configurationDisplayName("Station")
            .description("The next buses at the station you pick.")
            .supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct StationEntry: TimelineEntry {
    let date: Date
    /// Nil until a station is picked.
    let station: StationEntity?
    let rows: [StationCountdown.Row]
    /// The last successful live fetch.
    let updatedAt: Date?
}

/// Fetches the station's arrivals on every reload and redraws once a minute, so
/// live minutes age into estimated clock times and then into the timetable
/// without waiting on WidgetKit's reload budget.
struct StationProvider: AppIntentTimelineProvider {
    private static let reload: TimeInterval = 5 * 60
    /// The backend fetches live vehicles only while some client is active: one
    /// sync tick (20 s) after waking it, the first fresh list is in.
    private static let syncTick: Duration = .seconds(21)

    private struct Wake: Decodable {
        let wasIdle: Bool
    }

    func placeholder(in _: Context) -> StationEntry {
        let now = Date()
        let later = { (minutes: Double) in
            [StationCountdown.Later(at: now.addingTimeInterval(minutes * 60), approximate: true)]
        }
        return StationEntry(date: now, station: StationEntity(id: 0, name: "Unirii"), rows: [
            .init(line: "25", routeType: 3, when: .minutes(2), headsign: "Disp. Clăbucet", later: later(12)),
            .init(
                line: "35", routeType: 3, when: .estimated(now.addingTimeInterval(6 * 60)),
                headsign: "Zorilor", later: later(21)
            ),
            .init(
                line: "101", routeType: 0, when: .scheduled(now.addingTimeInterval(9 * 60), exact: false),
                headsign: "Disp. Bucium", later: later(24)
            )
        ], updatedAt: now)
    }

    func snapshot(for configuration: StationWidgetIntent, in context: Context) async -> StationEntry {
        if context.isPreview, configuration.station == nil {
            return placeholder(in: context)
        }
        return await timeline(for: configuration, in: context).entries[0]
    }

    func timeline(for configuration: StationWidgetIntent, in _: Context) async -> Timeline<StationEntry> {
        guard let station = configuration.station else {
            return Timeline(entries: [StationEntry(date: Date(), station: nil, rows: [], updatedAt: nil)], policy: .never)
        }
        let snapshot = await refreshed(StationSnapshotStore.load(stopId: station.id), stopId: station.id)
        StationSnapshotStore.save(snapshot, stopId: station.id)
        let now = Date()
        let starred = Set(WidgetTimetableStore.favorites)
        let entries = StationCountdown.entryDates(from: now).map {
            StationEntry(
                date: $0, station: station, rows: snapshot.rows(at: $0, starred: starred), updatedAt: snapshot.fetchedAt
            )
        }
        return Timeline(entries: entries, policy: .after(now.addingTimeInterval(Self.reload)))
    }

    /// Whatever fails to load keeps what the snapshot already had.
    private func refreshed(_ snapshot: StationSnapshot, stopId: Int) async -> StationSnapshot {
        var snapshot = snapshot
        async let live = fetchLive(stopId: stopId)
        async let passes = snapshot.needsTimetable(at: Date()) ? fetchPasses(stopId: stopId) : nil
        if let (arrivals, fetchedAt) = await live {
            snapshot.live = arrivals
            snapshot.fetchedAt = fetchedAt
        }
        if let passes = await passes {
            snapshot.passes = passes
            snapshot.passesSavedAt = Date()
        }
        return snapshot
    }

    private func fetchLive(stopId: Int) async -> ([StationCountdown.Arrival], Date)? {
        if await wake() {
            try? await Task.sleep(for: Self.syncTick)
        }
        guard let rows = try? await ConvexHTTP.call(
            .query, "queries:stopArrivals", args: ["stopId": Double(stopId)], as: [StationFeed.LiveRow].self
        ) else { return nil }
        let fetchedAt = Date()
        return (rows.map { $0.arrival(fetchedAt: fetchedAt) }, fetchedAt)
    }

    /// Wakes the backend's live sync, and says whether it was asleep: its
    /// positions are then up to five minutes old until the next sync tick.
    private func wake() async -> Bool {
        let wake = try? await ConvexHTTP.call(.mutation, "activity:wake", as: Wake.self)
        return wake?.wasIdle == true
    }

    private func fetchPasses(stopId: Int) async -> [StationCountdown.Pass]? {
        let args = ["stopId": Double(stopId), "now": Date().timeIntervalSince1970 * 1000]
        let rows = try? await ConvexHTTP.call(.query, "queries:stopDayTimetable", args: args, as: [StationFeed.DayRow].self)
        return rows?.flatMap(\.stationPasses)
    }
}

/// The widget's refresh button: running it reloads the timeline, which wakes
/// the backend and fetches again.
struct RefreshStationIntent: AppIntent {
    static let title: LocalizedStringResource = "Refresh"
    static let isDiscoverable = false

    func perform() async throws -> some IntentResult {
        .result()
    }
}

struct StationWidgetView: View {
    let entry: StationEntry

    @Environment(\.widgetFamily) private var family

    var body: some View {
        content
            .containerBackground(.background, for: .widget)
            .widgetURL(entry.station.map { StationLink.url(stopId: $0.id) })
    }

    @ViewBuilder
    private var content: some View {
        if let station = entry.station {
            if family == .systemLarge {
                StationRowsBoard(
                    name: station.name, rows: entry.rows, updatedAt: entry.updatedAt, slots: StationSnapshot.rowLimit
                ) {
                    refresh
                }
            } else {
                StationColumnsBoard(
                    name: station.name, rows: Array(entry.rows.prefix(Self.mediumRows)), updatedAt: entry.updatedAt,
                    fillsHeight: true
                ) {
                    refresh
                }
            }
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

    private static let mediumRows = 3

    private var refresh: some View {
        Button(intent: RefreshStationIntent()) {
            StationRefreshGlyph()
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Refresh")
    }
}
