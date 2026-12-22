@testable import Busu
import Foundation

/// The made-up city the shots draw: line 25 and its neighbours, on a Tuesday morning.
enum ShotData {
    /// 15 December 2026, 10:24 in Cluj.
    static let now = Date(timeIntervalSince1970: 1_797_323_040)

    // MARK: - Lines

    static let line = Route(routeId: 25, shortName: "25", longName: "Bucium - Unirii", routeType: 11)

    static let lines = [
        Route(routeId: 5, shortName: "5", longName: "P-ța Gării - Aeroport", routeType: 11),
        Route(routeId: 9, shortName: "9", longName: "Bucium - P-ța Gării", routeType: 3),
        Route(routeId: 24, shortName: "24", longName: "Bucium - Vivo Center", routeType: 3),
        line,
        Route(routeId: 250, shortName: "25N", longName: "Bucium - Unirii", routeType: 3),
        Route(routeId: 35, shortName: "35", longName: "Zorilor - P-ța Gării", routeType: 3),
        Route(routeId: 102, shortName: "102", longName: "Bucium - B-dul Muncii", routeType: 0),
        Route(routeId: 126, shortName: "M26", longName: "Cluj-Napoca - Florești", routeType: 3)
    ]

    static let favoriteLines = lines.filter { ["25", "102"].contains($0.shortName) }

    // MARK: - The line sheet

    /// Line 25's stops each way, two minutes apart on a straight street.
    static let stops: [Int: [PlainStopWithTime]] = [0: ride(stopNames), 1: ride(stopNames.reversed())]

    private static let stopNames = [
        "Bucium", "Grigore Alexandrescu", "Cluj Arena", "Sala Sporturilor", "Piața Mihai Viteazu",
        "Memorandumului", "Regionala CFR", "Clinicilor", "Unirii"
    ]

    private static func ride(_ names: [String]) -> [PlainStopWithTime] {
        names.enumerated().map { index, name in
            PlainStopWithTime(
                _id: "\(name)-\(index)", stopId: index, stopName: name, stopDesc: nil,
                stopLat: latitude(atStop: Double(index)), stopLon: 23.6, locationType: nil, stopCode: nil,
                arrivalTime: String(format: "10:%02d", 16 + index * 2), sequence: index
            )
        }
    }

    private static func latitude(atStop position: Double) -> Double {
        46.75 + position * 0.004
    }

    static let connections: [Int: [ConnectingRoute]] = [
        4: [24, 35, 102].compactMap { id in lines.first { $0.routeId == id } }.map {
            ConnectingRoute(routeId: $0.routeId, routeShortName: $0.shortName, routeType: $0.routeType)
        },
        7: [ConnectingRoute(routeId: 9, routeShortName: "9", routeType: 3)]
    ]

    /// Out on line 25, halfway between its fourth and fifth stops.
    static let bus = Vehicle(
        _id: "bus-25", label: nil, latitude: latitude(atStop: 3.5), longitude: 23.6, timestamp: "2026-12-15T08:23:40Z",
        speed: nil, routeId: line.routeId, tripId: "25_0", routeShortName: line.shortName, routeColor: nil,
        routeType: line.routeType, wheelchairAccessible: nil, bikeAccessible: nil
    )

    static let busMinutes = [4: 1, 5: 3, 6: 6, 7: 8, 8: 11]

    static let schedule: [PlainSchedule] = {
        let rows = [("lv", 8), ("s", 15), ("d", 20)].map { day, every in
            """
            {"_id":"25_\(day)","routeShortName":"25","serviceDay":"\(day)","routeLongName":"Bucium - Unirii",
             "serviceName":"","serviceStart":"01.11.2026","inStopName":"Bucium","outStopName":"Unirii",
             "inDepartures":\(departures(from: 5 * 60, every: every)),
             "outDepartures":\(departures(from: 5 * 60 + 25, every: every))}
            """
        }
        let json = Data("[\(rows.joined(separator: ","))]".utf8)
        return (try? JSONDecoder().decode([PlainSchedule].self, from: json)) ?? []
    }()

    private static func departures(from first: Int, every: Int) -> [String] {
        stride(from: first, to: 23 * 60, by: every).map { Departure.clock($0) }
    }

    // MARK: - The station sheet

    static let station = PlainStop(
        _id: "station", stopId: 4, stopName: "Piața Mihai Viteazu", stopDesc: nil,
        stopLat: latitude(atStop: 4), stopLon: 23.6, locationType: nil, stopCode: nil
    )

    /// Two fresh buses, one seen a while ago, and two lines with only a timetable.
    static let arrivals = StationArrivalsSource(
        arrivals: { _ in
            AsyncThrowingStream { feed in
                feed.yield([
                    arrival("25", type: 11, to: "Unirii", in: 1),
                    arrival("25", type: 11, to: "Unirii", in: 9),
                    arrival("35", type: 3, to: "P-ța Gării", in: 6),
                    arrival("24", type: 3, to: "Vivo Center", in: 12, seenMinutesAgo: 4)
                ])
            }
        },
        timetable: { _ in
            [17, 25].map { pass("25", type: 11, to: "Unirii", in: $0) }
                + [16, 26].map { pass("35", type: 3, to: "P-ța Gării", in: $0) }
                + [8, 20, 32].map { pass("102", type: 0, to: "B-dul Muncii", in: $0, exact: true) }
                + [14, 34, 54].map { pass("9", type: 3, to: "Disp. Bucium", in: $0) }
        }
    )

    private static func arrival(
        _ line: String, type: Int, to headsign: String, in minutes: Int, seenMinutesAgo: Double = 0
    ) -> StopArrival {
        StopArrival(
            vehicleId: "\(line)-\(minutes)", label: nil, routeId: Int(line)!, routeShortName: line, routeType: type,
            routeColor: nil, tripId: "\(line)_0", headsign: headsign, etaMinutes: minutes, stopsAway: minutes,
            positionAt: now.addingTimeInterval(-seenMinutesAgo * 60).timeIntervalSince1970 * 1000
        )
    }

    private static func pass(_ line: String, type: Int, to headsign: String, in minutes: Double, exact: Bool = false) -> StopPass {
        StopPass(
            routeId: Int(line)!, routeShortName: line, routeType: type, tripId: "\(line)_0", directionId: 0,
            headsign: headsign, at: now.addingTimeInterval(minutes * 60).timeIntervalSince1970 * 1000, exact: exact
        )
    }
}
