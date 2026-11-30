import SwiftUI
import WidgetKit

/// Every in-app sample's frozen world: 9:41 in Cluj, the stations, lines and
/// buses the onboarding cards, What's New, the gift page and the paywall draw
/// with the real views. Each feature keeps only its own numbers.
enum WidgetSamples {
    /// Today at 9:41 in Cluj.
    static var now: Date {
        calendar.date(bySettingHour: 9, minute: 41, second: 0, of: .now) ?? .now
    }

    /// "9:41", as the Lock Screen's clock reads: no leading zero. Sample
    /// departures keep the app's "09:41".
    static let lockScreenClock = "9:41"

    /// Clock times every `every` minutes from `first` up to (not including)
    /// `last`, in minutes after midnight: "05:02", "05:08", …
    static func departures(from first: Int, to last: Int, every: Int) -> [String] {
        stride(from: first, to: last, by: every).map { String(format: "%02d:%02d", $0 / 60, $0 % 60) }
    }

    /// A terminal leaving at the same times every service day.
    static func terminal(_ name: String, from first: Int, to last: Int, every: Int) -> WidgetTimetable.Terminal {
        let times = departures(from: first, to: last, every: every)
        let days = Dictionary(uniqueKeysWithValues: ServiceDay.allCases.map { ($0.rawValue, times) })
        return .init(name: name, departures: days)
    }

    /// Line 25 from Clăbucet every six minutes: 9:38 just left, then 9:44, 9:50, 9:56.
    static let line25Clabucet = terminal("Clăbucet", from: 5 * 60 + 2, to: 23 * 60, every: 6)

    /// Line 25's board on the Lock Screen, from `line25Clabucet`.
    static func line25(_ family: WidgetFamily) -> BoardEntry {
        let terminal = line25Clabucet
        let board = DepartureBoard(terminal: terminal, at: now, rows: family.boardRows(lines: 1), calendar: calendar)
        let column = BoardEntry.Column(terminal: TerminalName.display(terminal.name), board: board)
        return BoardEntry(date: now, content: .lines([.init(shortName: "25", columns: [column])]))
    }

    /// A station sheet's row: `line`'s next bus live in `minutes`, then the
    /// ones `later` minutes after 9:41.
    static func stationLine(
        _ line: String, _ mode: TransitMode = .bus, headsign: String, minutes: Int, later: [Double]
    ) -> StationLine {
        let arrival = StopArrival(
            vehicleId: line, label: nil, routeId: 0, routeShortName: line, routeType: mode.rawValue, routeColor: nil,
            tripId: line, headsign: headsign, etaMinutes: minutes, stopsAway: 1, positionAt: 0
        )
        return StationLine(
            tripId: line, routeId: 0, routeShortName: line, routeType: mode.rawValue, headsign: headsign,
            arrival: arrival, when: .minutes(minutes),
            later: later.map { .init(at: now.addingTimeInterval($0 * 60), approximate: false) }, minutesAway: minutes
        )
    }

    private static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = City.timeZone
        return calendar
    }
}

/// A sample line's GTFS route type.
enum TransitMode: Int {
    case tram = 0, bus = 3, trolleybus = 11
}

/// A station as the widget would show it. The medium widget shows the first three rows.
struct StationWidgetSample {
    var name: String
    var rows: [StationCountdown.Row]
    var updatedAt: Date

    /// Unirii at 9:41: 25 live in 3 min, the 101 tram at 9:52, 35 live in 7 min.
    static var unirii: StationWidgetSample {
        let now = WidgetSamples.now
        return StationWidgetSample(name: "Unirii", rows: [
            row("25", .trolleybus, .minutes(3), "Bucium", later: [(9, false), (15, true)]),
            row(
                "101", .tram, .scheduled(now.addingTimeInterval(11 * 60), exact: true), "P-ța Gării",
                later: [(23, false)]
            ),
            row("35", .bus, .minutes(7), "Zorilor", later: [(19, true), (31, true)]),
            row("24B", .bus, .minutes(12), "VIVO!", later: [(26, true)]),
            row(
                "24", .bus, .scheduled(now.addingTimeInterval(16 * 60), exact: false), "Grigorescu",
                later: [(36, true)]
            )
        ], updatedAt: now)
    }

    /// Piața Mihai Viteazu at 9:41: 35, 9 and 4, all live, in 4, 7 and 11 min.
    static var mihaiViteazu: StationWidgetSample {
        StationWidgetSample(name: "Piața Mihai Viteazu", rows: [
            row("35", .bus, .minutes(4), "Zorilor", later: [(16, true)]),
            row("9", .bus, .minutes(7), "Bucium", later: [(21, true)]),
            row("4", .trolleybus, .minutes(11), "Aurel Vlaicu", later: [(25, true)])
        ], updatedAt: WidgetSamples.now)
    }

    /// The same board `minutes` earlier: every live bus that much further out.
    func earlier(by minutes: Int) -> StationWidgetSample {
        var sample = self
        sample.rows = rows.map { row in
            guard case let .minutes(due) = row.when else { return row }
            return row.due(in: due + minutes)
        }
        return sample
    }

    /// `later` is minutes after 9:41 and whether that bus is only roughly then.
    private static func row(
        _ line: String, _ mode: TransitMode, _ when: StationCountdown.When, _ headsign: String,
        later: [(minutes: Double, approximate: Bool)]
    ) -> StationCountdown.Row {
        StationCountdown.Row(
            line: line, routeType: mode.rawValue, when: when, headsign: headsign,
            later: later.map {
                .init(at: WidgetSamples.now.addingTimeInterval($0.minutes * 60), approximate: $0.approximate)
            }
        )
    }
}

extension StationCountdown.Row {
    /// The same row with its bus live in `minutes`.
    func due(in minutes: Int) -> Self {
        .init(line: line, routeType: routeType, when: .minutes(minutes), headsign: headsign, later: later)
    }
}
