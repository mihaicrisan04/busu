import Foundation

/// The backend's rows for a station, as the widget, a watched station and the
/// app's station sheet read them.
enum StationFeed {
    /// `queries:stopArrivals`, as the widget reads it.
    struct LiveRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let etaMinutes: Int
        let positionAt: Double
        let headsign: String?

        func arrival(fetchedAt: Date) -> StationCountdown.Arrival {
            .init(
                line: routeShortName,
                routeType: routeType,
                etaMinutes: etaMinutes,
                positionAt: positionAt,
                fetchedAt: fetchedAt,
                headsign: headsign
            )
        }
    }

    /// `queries:stopDayTimetable`: every pass of one line+direction today
    /// (epoch milliseconds, ascending), `exact` at the line's first stop.
    struct DayRow: Decodable {
        let routeShortName: String
        let routeType: Int
        let directionId: Int
        let headsign: String
        let passes: [Double]
        @FalseIfMissing var exact: Bool = false

        var stationPasses: [StationCountdown.Pass] {
            passes.map {
                .init(
                    line: routeShortName,
                    routeType: routeType,
                    at: Date(epochMilliseconds: $0),
                    exact: exact,
                    headsign: headsign
                )
            }
        }
    }
}
