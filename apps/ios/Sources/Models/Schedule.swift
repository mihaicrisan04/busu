import Foundation

/// One service day's departure timetable for a line, from `actions:getRouteSchedule`
/// (originally scraped from ctpcj.ro). `inDepartures` / `outDepartures` are two
/// independent per-terminal lists of "HH:MM" departures. Cached per line in
/// SwiftData (`LocalSchedule`), like shapes.
struct PlainSchedule: Decodable, Identifiable, Equatable {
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
    }
}
