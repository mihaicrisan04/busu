import CoreLocation
import Foundation

/// Learns where the user lives from `CLVisit` events and fires the Vinerea
/// Verde reminder the moment they leave home on a Friday morning. Owns its own
/// `CLLocationManager` (separate from the map's `LocationService`) because the
/// visits API is delegate-based and the manager must exist at launch to receive
/// the visit that relaunched a terminated app. Everything stays on-device: a
/// rolling six-week visit log in Application Support and the inferred home in
/// UserDefaults. Low-confidence inference returns no home and the scheduled
/// 07:30 fallback carries the feature alone.
final class HomeInferenceService: NSObject, CLLocationManagerDelegate {
    static let shared = HomeInferenceService()

    private let manager = CLLocationManager()
    private var monitoring = false

    override private init() {
        super.init()
        manager.delegate = self
    }

    func start() {
        guard !monitoring else { return }
        monitoring = true
        manager.startMonitoringVisits()
    }

    func stop() {
        monitoring = false
        manager.stopMonitoringVisits()
    }

    func requestAlwaysAuthorization() {
        manager.requestAlwaysAuthorization()
    }

    var hasAlwaysAuthorization: Bool {
        manager.authorizationStatus == .authorizedAlways
    }

    // MARK: - Visit handling

    func locationManager(_: CLLocationManager, didVisit visit: CLVisit) {
        // arrival-only events come with departure still unknown; the same visit
        // arrives again as a complete interval when the user leaves
        guard visit.departureDate != .distantFuture else { return }
        let record = VisitRecord(
            latitude: visit.coordinate.latitude,
            longitude: visit.coordinate.longitude,
            arrival: visit.arrivalDate,
            departure: visit.departureDate
        )
        appendToLog(record)
        home = Self.inferHome(from: loadLog())
        evaluateDeparture(record)
    }

    private func evaluateDeparture(_ record: VisitRecord) {
        let lastFired = UserDefaults.standard.string(forKey: NotificationService.lastFiredKey)
        guard UserDefaults.standard.bool(forKey: NotificationService.enabledKey),
              FridayTrigger.shouldFire(now: record.departure, lastFired: lastFired),
              let home,
              home.contains(record.coordinate),
              LocationService.isInCluj(record.coordinate)
        else { return }
        Task { await NotificationService.fireLeaveHomeNow() }
    }

    #if DEBUG
        /// Drives the exact production departure path with a synthetic visit at
        /// the learned home (or straight to the notification if none learned).
        func simulateFridayDeparture() {
            UserDefaults.standard.removeObject(forKey: NotificationService.lastFiredKey)
            guard let home, FridayTrigger.shouldFire(now: Date(), lastFired: nil) else {
                // not a friday morning, or no learned home — force the fire so
                // the notification itself is still testable
                Task { await NotificationService.fireLeaveHomeNow() }
                return
            }
            let record = VisitRecord(
                latitude: home.latitude,
                longitude: home.longitude,
                arrival: Date().addingTimeInterval(-8 * 3600),
                departure: Date()
            )
            evaluateDeparture(record)
        }
    #endif

    // MARK: - Learned home

    private(set) var home: Home? {
        get {
            UserDefaults.standard.data(forKey: "friday.home")
                .flatMap { try? JSONDecoder().decode(Home.self, from: $0) }
        }
        set {
            let defaults = UserDefaults.standard
            guard let newValue, let data = try? JSONEncoder().encode(newValue) else {
                defaults.removeObject(forKey: "friday.home")
                return
            }
            defaults.set(data, forKey: "friday.home")
        }
    }

    // MARK: - Visit log (rolling 6 weeks, Application Support)

    private var logURL: URL {
        let directory = FileManager.default.urls(
            for: .applicationSupportDirectory, in: .userDomainMask
        )[0]
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        return directory.appendingPathComponent("visit-log.json")
    }

    private func loadLog() -> [VisitRecord] {
        guard let data = try? Data(contentsOf: logURL) else { return [] }
        return (try? JSONDecoder().decode([VisitRecord].self, from: data)) ?? []
    }

    private func appendToLog(_ record: VisitRecord) {
        let cutoff = Date().addingTimeInterval(-6 * 7 * 24 * 3600)
        var log = loadLog().filter { $0.departure > cutoff }
        log.append(record)
        if let data = try? JSONEncoder().encode(log) {
            try? data.write(to: logURL, options: .atomic)
        }
    }

    // MARK: - Home scoring (pure, unit-tested)

    /// Grid-cluster visits into ~150 m cells and score each cell together with
    /// its 8 neighbours by overnight hours (overlap with 00:00–06:00 Cluj time).
    /// Home is the top cluster only when it has at least 3 overnight stays and
    /// twice the runner-up's score — below that confidence we return nil.
    static func inferHome(
        from records: [VisitRecord],
        calendar: Calendar = FridayTrigger.clujCalendar
    ) -> Home? {
        var cells: [Cell: CellStats] = [:]
        for record in records {
            let hours = overnightHours(of: record, calendar: calendar)
            guard hours > 0 else { continue }
            cells[Cell(for: record), default: CellStats()].add(record, hours: hours)
        }
        guard !cells.isEmpty else { return nil }

        func cluster(around cell: Cell) -> CellStats {
            cell.withNeighbors().reduce(into: CellStats()) { merged, neighbor in
                cells[neighbor].map { merged.merge($0) }
            }
        }

        let clusters = cells.keys.map { (cell: $0, stats: cluster(around: $0)) }
        guard let top = clusters.max(by: { $0.stats.hours < $1.stats.hours }) else { return nil }
        let runnerUp = clusters
            .filter { !top.cell.withNeighbors().contains($0.cell) }
            .map(\.stats.hours)
            .max() ?? 0
        guard top.stats.stays >= 3, top.stats.hours >= 2 * runnerUp else { return nil }
        return top.stats.home
    }

    private struct CellStats {
        var hours = 0.0
        var stays = 0
        var latSum = 0.0, lonSum = 0.0

        mutating func add(_ record: VisitRecord, hours added: Double) {
            hours += added
            stays += added >= 2 ? 1 : 0
            latSum += record.latitude * added
            lonSum += record.longitude * added
        }

        mutating func merge(_ other: CellStats) {
            hours += other.hours
            stays += other.stays
            latSum += other.latSum
            lonSum += other.lonSum
        }

        var home: Home {
            Home(latitude: latSum / hours, longitude: lonSum / hours, radius: 150)
        }
    }

    /// Total overlap of the visit interval with 00:00–06:00 windows, in hours.
    static func overnightHours(of record: VisitRecord, calendar: Calendar) -> Double {
        guard record.isComplete, record.departure > record.arrival else { return 0 }
        var total = 0.0
        var night = calendar.startOfDay(for: record.arrival)
        while night <= record.departure {
            let windowEnd = night.addingTimeInterval(6 * 3600)
            let overlap = min(record.departure, windowEnd).timeIntervalSince(
                max(record.arrival, night)
            )
            total += max(0, overlap)
            guard let next = calendar.date(byAdding: .day, value: 1, to: night) else { break }
            night = next
        }
        return total / 3600
    }

    /// ~150 m grid cell keyed by integer lat/lon steps (lon step widened for
    /// Cluj's latitude so cells stay roughly square).
    struct Cell: Hashable {
        let x: Int
        let y: Int

        init(for record: VisitRecord) {
            y = Int((record.latitude / 0.00135).rounded())
            x = Int((record.longitude / 0.00197).rounded())
        }

        private init(x: Int, y: Int) {
            self.x = x
            self.y = y
        }

        func withNeighbors() -> [Cell] {
            (-1 ... 1).flatMap { dy in
                (-1 ... 1).map { dx in Cell(x: x + dx, y: y + dy) }
            }
        }
    }
}

struct VisitRecord: Codable, Equatable {
    let latitude: Double
    let longitude: Double
    let arrival: Date
    let departure: Date

    /// CLVisit marks an unknown arrival as `.distantPast` and an unknown departure as `.distantFuture`.
    var isComplete: Bool {
        arrival != .distantPast && departure != .distantFuture
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }
}

struct Home: Codable, Equatable {
    let latitude: Double
    let longitude: Double
    let radius: Double

    /// Departure counts as "from home" within the cluster radius plus visit
    /// coordinate slack.
    func contains(_ coordinate: CLLocationCoordinate2D) -> Bool {
        let here = CLLocation(latitude: latitude, longitude: longitude)
        let there = CLLocation(latitude: coordinate.latitude, longitude: coordinate.longitude)
        return here.distance(from: there) <= radius + 100
    }
}
