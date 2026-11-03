import AppIntents
import SwiftUI
import WidgetKit

/// One station: the next bus of up to three lines, live while it can be trusted
/// and from the timetable otherwise.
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
        return StationEntry(date: now, station: StationEntity(id: 0, name: "Unirii"), rows: [
            .init(line: "25", routeType: 3, when: .minutes(2)),
            .init(line: "35", routeType: 3, when: .estimated(now.addingTimeInterval(6 * 60))),
            .init(line: "101", routeType: 0, when: .scheduled(now.addingTimeInterval(9 * 60)))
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
        let entries = StationCountdown.entryDates(from: now).map {
            StationEntry(date: $0, station: station, rows: snapshot.rows(at: $0), updatedAt: snapshot.fetchedAt)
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
        if let (passes, wholeDay) = await passes {
            snapshot.passes = passes
            snapshot.passesAreWholeDay = wholeDay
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
        do {
            return try await ConvexHTTP.call(.mutation, "activity:wake", as: Wake.self)?.wasIdle ?? true
        } catch is ConvexHTTP.Failure {
            // a backend from before `activity:wake`
            _ = try? await ConvexHTTP.call(.mutation, "activity:heartbeat", as: String.self)
            return true
        } catch {
            return false
        }
    }

    /// The whole day's passes, or only each line's next one from a backend
    /// without `stopDayTimetable`.
    private func fetchPasses(stopId: Int) async -> ([StationCountdown.Pass], Bool)? {
        let args = ["stopId": Double(stopId), "now": Date().timeIntervalSince1970 * 1000]
        do {
            let rows = try await ConvexHTTP.call(.query, "queries:stopDayTimetable", args: args, as: [StationFeed.DayRow].self)
            return (rows?.flatMap(\.stationPasses) ?? [], true)
        } catch is ConvexHTTP.Failure {
            let rows = try? await ConvexHTTP.call(.query, "queries:stopTimetable", args: args, as: [StationFeed.NextPassRow].self)
            return rows.map { ($0.map(\.stationPass), false) }
        } catch {
            return nil
        }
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

    var body: some View {
        content
            .containerBackground(.background, for: .widget)
            .widgetURL(entry.station.map { StationLink.url(stopId: $0.id) })
    }

    @ViewBuilder
    private var content: some View {
        if let station = entry.station {
            VStack(alignment: .leading, spacing: 0) {
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(verbatim: station.name)
                        .font(.system(size: 15, weight: .heavy, design: .rounded))
                        .lineLimit(1)
                    Spacer(minLength: 4)
                    if let updatedAt = entry.updatedAt {
                        Text("Updated at \(StationCountdown.clock(updatedAt))")
                            .font(.system(size: 11, weight: .bold, design: .rounded))
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Button(intent: RefreshStationIntent()) {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 12, weight: .heavy, design: .rounded))
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Refresh")
                }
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
                            StationWhen(row: row)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .invalidatableContent()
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
                    Image(systemName: "dot.radiowaves.up.forward")
                        .font(.system(size: 10, weight: .heavy))
                        .foregroundStyle(Color(TransitPalette.color(forRouteType: row.routeType, tone: .purple)))
                        .accessibilityLabel("Live")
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
