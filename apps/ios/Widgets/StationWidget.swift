import AppIntents
import SwiftUI
import WidgetKit

/// One station: the next bus of two lines (small), up to three (medium) or up to seven with
/// where each goes and the two buses after (large), live while it can be
/// trusted and from the timetable otherwise. Starred lines lead.
struct StationWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: "StationWidget", intent: StationWidgetIntent.self, provider: StationProvider()
        ) { StationWidgetView(entry: $0) }
            .configurationDisplayName("Station")
            .description("The next buses at the station you pick.")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

struct StationEntry: TimelineEntry {
    let date: Date
    /// Nil until a station is picked.
    let station: StationEntity?
    let rows: [StationCountdown.Row]
    /// The last successful live fetch.
    let updatedAt: Date?
    /// Busu+ only, after the gift (BUSU-122).
    var isLocked = false

    static func locked(_ station: StationEntity, at date: Date) -> StationEntry {
        StationEntry(date: date, station: station, rows: [], updatedAt: nil, isLocked: true)
    }
}

/// Fetches the station's arrivals on every reload and redraws once a minute, so
/// live minutes age into estimated clock times and then into the timetable
/// without waiting on WidgetKit's reload budget. Locked, it fetches nothing.
struct StationProvider: AppIntentTimelineProvider {
    /// Right after an update iOS can hand over a picked station as nil, so
    /// without one the widget looks again instead of staying empty.
    private static let stationRetry: TimeInterval = 15 * 60
    /// A purchase reloads every timeline, so a locked one hardly needs to.
    private static let lockedReload: TimeInterval = 6 * 60 * 60
    /// The backend fetches live vehicles only while some client is active: one
    /// sync tick (20 s) after waking it, the first fresh list is in.
    private static let syncTick: Duration = .seconds(21)
    /// iOS kills a reload after 30 s (45 s in the background), retries once and
    /// then waits an hour. What isn't in by now falls back on the snapshot.
    private static let loadLimit: Duration = .seconds(25)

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
        if context.isPreview, configuration.station == nil || PlusGate.saved.isLocked(at: Date()) {
            return placeholder(in: context)
        }
        return await timeline(for: configuration, in: context).entries[0]
    }

    func timeline(for configuration: StationWidgetIntent, in _: Context) async -> Timeline<StationEntry> {
        guard let station = configuration.station else {
            return Timeline(
                entries: [StationEntry(date: Date(), station: nil, rows: [], updatedAt: nil)],
                policy: .after(Date().addingTimeInterval(Self.stationRetry))
            )
        }
        let gate = await PlusGate.current()
        guard !gate.isLocked(at: Date()) else {
            return Timeline(
                entries: [.locked(station, at: Date())], policy: .after(Date().addingTimeInterval(Self.lockedReload))
            )
        }
        var (snapshot, isOnlyWoken) = await refreshed(
            StationSnapshotStore.load(stopId: station.id), stopId: station.id
        )
        if !station.name.isEmpty {
            snapshot.stationName = station.name
        }
        let now = Date()
        let nextReload = snapshot.nextReload(isOnlyWoken: isOnlyWoken, at: now)
        StationSnapshotStore.save(snapshot, stopId: station.id)
        let starred = Set(WidgetTimetableStore.favorites)
        let entries = gate.entryDates(StationCountdown.entryDates(from: now)).map { date in
            gate.isLocked(at: date)
                ? .locked(station, at: date)
                : StationEntry(
                    date: date, station: station, rows: snapshot.rows(at: date, starred: starred),
                    updatedAt: snapshot.fetchedAt
                )
        }
        return Timeline(entries: entries, policy: .after(now.addingTimeInterval(nextReload)))
    }

    /// Whatever fails to load keeps what the snapshot already had. The station
    /// list is refreshed here too, as iOS may suspend the widget right after.
    private func refreshed(
        _ snapshot: StationSnapshot, stopId: Int
    ) async -> (snapshot: StationSnapshot, isOnlyWoken: Bool) {
        var snapshot = snapshot
        let needsTimetable = snapshot.needsTimetable(at: Date())
        let deadline = ContinuousClock.now + Self.loadLimit
        async let stationList: Void? = withTimeLimit(until: deadline) { await StationDirectory.refreshIfExpired() }
        async let passes = withTimeLimit(until: deadline) { needsTimetable ? await fetchPasses(stopId: stopId) : nil }
        let wasIdle = await withTimeLimit(until: deadline) { await wake() } == true
        let live = await withTimeLimit(until: deadline) { await fetchLive(stopId: stopId, wasIdle: wasIdle) }
        if let (arrivals, fetchedAt) = live {
            snapshot.live = arrivals
            snapshot.fetchedAt = fetchedAt
        }
        if let passes = await passes {
            snapshot.passes = passes
            snapshot.passesSavedAt = Date()
        }
        await stationList
        return (snapshot, isOnlyWoken: wasIdle && live == nil)
    }

    private func fetchLive(stopId: Int, wasIdle: Bool) async -> ([StationCountdown.Arrival], Date)? {
        if wasIdle {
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
            .widgetURL(
                entry.isLocked
                    ? PlusLink.url(page: .station, trigger: .widget)
                    : entry.station.map { StationLink.url(stopId: $0.id, from: .widget) } ?? StationLink.widget
            )
    }

    @ViewBuilder
    private var content: some View {
        if let station = entry.station, entry.isLocked {
            LockedBoard(title: station.name, message: .widgetsLocked, size: lockedSize)
        } else if let station = entry.station {
            switch family {
            case .systemLarge:
                StationRowsBoard(
                    name: station.name, rows: entry.rows, updatedAt: entry.updatedAt, slots: StationSnapshot.rowLimit
                ) {
                    refresh
                }
            case .systemSmall:
                StationStackBoard(
                    name: station.name, rows: Array(entry.rows.prefix(Self.smallRows)), updatedAt: entry.updatedAt
                ) {
                    refresh
                }
            default:
                StationColumnsBoard(
                    name: station.name, rows: Array(entry.rows.prefix(Self.mediumRows)), updatedAt: entry.updatedAt,
                    fillsHeight: true
                ) {
                    refresh
                }
            }
        } else {
            BoardMessage(title: "Choose a station", detail: "Touch and hold the widget, then Edit Widget.", family: family)
        }
    }

    private static let smallRows = 2
    private static let mediumRows = 3

    private var lockedSize: LockedBoard.Size {
        switch family {
        case .systemSmall: .small
        case .systemLarge: .large
        default: .medium
        }
    }

    private var refresh: some View {
        Button(intent: RefreshStationIntent()) {
            StationRefreshGlyph()
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Refresh")
    }
}
