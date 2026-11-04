import Foundation

/// The backend's rows for a station, as the widget and a watched station read them.
enum StationFeed {
    /// `queries:stopArrivals`, as the widget reads it.
    struct LiveRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let etaMinutes: Int
        let positionAt: Double

        func arrival(fetchedAt: Date) -> StationCountdown.Arrival {
            .init(
                line: routeShortName, routeType: routeType, etaMinutes: etaMinutes, positionAt: positionAt, fetchedAt: fetchedAt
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
