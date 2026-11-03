import Foundation
import SwiftData

/// Cached timetable row for one (line, service day). Keyed logically by
/// (routeShortName, serviceDay); the cache replaces all rows for a line on
/// refresh, so no unique constraint is needed. `cachedAt` is informational:
/// every line open refetches, so nothing expires by age.
@Model
final class LocalSchedule {
    var routeShortName: String
    var serviceDay: String
    var routeLongName: String
    var serviceName: String
    var serviceStart: String
    var inStopName: String
    var outStopName: String
    var inDepartures: [String]
    var outDepartures: [String]
    var cachedAt: Date

    init(
        routeShortName: String,
        serviceDay: String,
        routeLongName: String,
        serviceName: String,
        serviceStart: String,
        inStopName: String,
        outStopName: String,
        inDepartures: [String],
        outDepartures: [String],
        cachedAt: Date = Date()
    ) {
        self.routeShortName = routeShortName
        self.serviceDay = serviceDay
        self.routeLongName = routeLongName
        self.serviceName = serviceName
        self.serviceStart = serviceStart
        self.inStopName = inStopName
        self.outStopName = outStopName
        self.inDepartures = inDepartures
        self.outDepartures = outDepartures
        self.cachedAt = cachedAt
    }
}
