import AppIntents
import WidgetKit

/// A station in the widget picker, by stop id.
struct StationEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Station"
    static let defaultQuery = StationQuery()

    let id: Int
    let name: String

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: LocalizedStringResource(stringLiteral: name))
    }
}

struct StationQuery: EntityStringQuery {
    /// Runs before every reload, on its time: what's saved answers at once.
    func entities(for identifiers: [Int]) async throws -> [StationEntity] {
        var entities: [StationEntity] = []
        for id in identifiers {
            await entities.append(StationEntity(id: id, name: StationDirectory.name(of: id)))
        }
        return entities
    }

    func suggestedEntities() async throws -> [StationEntity] {
        await StationDirectory.stations()
    }

    /// Case- and diacritic-insensitive, so "piata" finds "Piața Unirii".
    func entities(matching string: String) async throws -> [StationEntity] {
        try await suggestedEntities().filter { $0.name.localizedStandardContains(string) }
    }
}

struct StationWidgetIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Station"
    static let description = IntentDescription("The next buses at the station you pick.")

    @Parameter(title: "Station")
    var station: StationEntity?
}

/// Every station by name, fetched from the backend and kept for a week in the
/// extension's caches: stops change a few times a year.
enum StationDirectory {
    private struct Stop: Codable {
        let stopId: Int
        let stopName: String
    }

    /// The reload still has its own loading to do after this.
    private static let nameLimit: Duration = .seconds(3)
    private static let maxAge: TimeInterval = 7 * 24 * 60 * 60

    private static var fileURL: URL? {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first?
            .appendingPathComponent("stations.json")
    }

    /// For the picker, which has nothing to show without them, so it waits.
    static func stations() async -> [StationEntity] {
        var stops = cached(fresh: true)
        if stops == nil {
            stops = await fetched() ?? cached(fresh: false)
        }
        return (stops ?? [])
            .map { StationEntity(id: $0.stopId, name: $0.stopName) }
            .sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending }
    }

    static func name(of stopId: Int) async -> String {
        let saved = cached(fresh: false)?.first { $0.stopId == stopId }?.stopName
            ?? StationSnapshotStore.load(stopId: stopId).stationName
        if let saved {
            return saved
        }
        let stops = await withTimeLimit(until: .now + nameLimit) { await fetched() }
        return stops?.first { $0.stopId == stopId }?.stopName ?? ""
    }

    static func refreshIfExpired() async {
        if cached(fresh: true) == nil {
            _ = await fetched()
        }
    }

    private static func cached(fresh: Bool) -> [Stop]? {
        guard let url = fileURL, let data = try? Data(contentsOf: url) else { return nil }
        if fresh {
            let savedAt = (try? url.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate
            guard let savedAt, Date().timeIntervalSince(savedAt) < maxAge else { return nil }
        }
        return try? JSONDecoder().decode([Stop].self, from: data)
    }

    private static func fetched() async -> [Stop]? {
        guard let stops = try? await ConvexHTTP.call(.action, "actions:getAllStops", as: [Stop].self),
              !stops.isEmpty
        else { return nil }
        if let url = fileURL, let data = try? JSONEncoder().encode(stops) {
            try? data.write(to: url, options: .atomic)
        }
        return stops
    }
}
