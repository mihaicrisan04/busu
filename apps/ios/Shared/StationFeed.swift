import Foundation

/// The backend's rows for a station, as the widget and a watched station read them.
enum StationFeed {
    /// `queries:stopArrivals`. `etaMinutes` already counts from when the backend
    /// answered, so the arrival is anchored on the fetch; `positionAt`, when the
    /// bus was seen, only says how far that estimate can be trusted.
    struct LiveRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let etaMinutes: Int
        let positionAt: Double

        func arrival(fetchedAt: Date) -> StationCountdown.Arrival {
            .init(
                line: routeShortName,
                routeType: routeType,
                arrival: fetchedAt.addingTimeInterval(Double(etaMinutes) * 60),
                seenAt: min(fetchedAt, Date(epochMilliseconds: positionAt))
            )
        }
    }

    /// `queries:stopDayTimetable`: every pass of one line+direction today,
    /// `exact` at the line's first stop.
    struct DayRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let passes: [Double]
        @FalseIfMissing var exact: Bool = false

        var stationPasses: [StationCountdown.Pass] {
            passes.map {
                .init(line: routeShortName, routeType: routeType, at: Date(epochMilliseconds: $0), exact: exact)
            }
        }
    }
}
