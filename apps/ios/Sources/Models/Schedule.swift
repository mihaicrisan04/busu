import Foundation

/// One service day's departure timetable for a line, from `actions:getRouteSchedule`
/// (originally scraped from ctpcj.ro). `inDepartures` / `outDepartures` are two
/// independent per-terminal lists of "HH:MM" departures. Cached per line in
/// SwiftData (`LocalSchedule`).
struct PlainSchedule: Codable, Identifiable, Equatable {
    let _id: String
    let routeShortName: String
    let serviceDay: String // "lv" | "s" | "d"
    let routeLongName: String
    let serviceName: String
    let serviceStart: String // valid-from, "DD.MM.YYYY"
    let inStopName: String
    let outStopName: String
    let inDepartures: [String]
    let outDepartures: [String]
    /// The version the backend served: a changed row never keeps its value.
    /// nil for a row read back from `LocalSchedule`.
    let syncedAt: Double?

    var id: String {
        _id
    }

    init(local: LocalSchedule) {
        _id = "\(local.routeShortName)_\(local.serviceDay)"
        routeShortName = local.routeShortName
        serviceDay = local.serviceDay
        routeLongName = local.routeLongName
        serviceName = local.serviceName
        serviceStart = local.serviceStart
        inStopName = local.inStopName
        outStopName = local.outStopName
        inDepartures = local.inDepartures
        outDepartures = local.outDepartures
        syncedAt = nil
    }
}

/// `actions:getChangedSchedules`: what differs from a saved copy of every line's timetables.
struct ScheduleChanges: Decodable {
    let changed: [PlainSchedule]
    let removed: [String]

    func applied(to rows: [PlainSchedule]) -> [PlainSchedule] {
        let stale = Set(changed.map(\.scheduleKey) + removed)
        return rows.filter { !stale.contains($0.scheduleKey) } + changed
    }
}

extension PlainSchedule {
    /// The backend's `scheduleKey`.
    var scheduleKey: String {
        "\(routeShortName):\(serviceDay)"
    }
}
