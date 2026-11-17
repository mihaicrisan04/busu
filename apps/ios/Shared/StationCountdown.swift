import Foundation

/// When a station's buses come, on the widget, the Live Activities and the
/// app's station screens alike. Live buses lie over the line's scheduled
/// passes, and only for as long as they can be trusted: minutes while fresh, an
/// estimated clock time while aging, then the timetable alone. Android keeps
/// the same rules (`StationBoard.kt`).
enum StationCountdown {
    /// A live bus as fetched: when it should reach the station, estimated from
    /// where it was seen (`seenAt`).
    struct Arrival: Codable, Equatable {
        let line: String
        let routeType: Int
        let arrival: Date
        let seenAt: Date
        /// Where it's headed; nil in snapshots saved before rows named it.
        var headsign: String?
    }

    /// A scheduled pass at the station: the line's published departure when
    /// the station is its first stop (`exact`), otherwise that departure plus
    /// an estimated ride, so only roughly when the bus comes.
    struct Pass: Codable, Equatable {
        let line: String
        let routeType: Int
        let at: Date
        @FalseIfMissing var exact: Bool = false
        /// Where it's headed; nil in snapshots saved before rows named it.
        var headsign: String?
    }

    /// A bus after a row's next one, shown as a clock time: "~22:58" unless
    /// it's a fresh live bus or the line's published departure.
    struct Later: Equatable {
        let at: Date
        let approximate: Bool
    }

    enum When: Equatable {
        /// Live and fresh: whole minutes to go.
        case minutes(Int)
        /// Live and fresh, counted down by the system between updates (Live
        /// Activities); it stops at zero, never counting back up.
        case countdown(to: Date)
        /// Live but aging: the clock time it should arrive ("~22:58").
        case estimated(Date)
        /// No trustworthy bus: the timetable's next pass, "22:58" when it's the
        /// published departure, "~22:58" when the ride to here is estimated.
        case scheduled(Date, exact: Bool)

        var isLive: Bool {
            switch self {
            case .minutes, .countdown: true
            case .estimated, .scheduled: false
            }
        }

        /// Shown with a "~" and read as "about".
        var isApproximate: Bool {
            switch self {
            case .minutes, .countdown: false
            case .estimated: true
            case let .scheduled(_, exact): !exact
            }
        }
    }

    /// A row on the widget or a watched station's Live Activity.
    struct Row: Equatable {
        let line: String
        let routeType: Int
        let when: When
        var headsign: String?
        /// The next buses of the same line and direction after this one.
        var later: [Later] = []
    }

    /// A live bus or a pass under the key its line groups by: a line, a line
    /// one way, a trip.
    struct Keyed<Key: Hashable, Value> {
        let key: Key
        let value: Value
    }

    /// One key's line at a station: its next bus, live while one can be
    /// trusted (`bus`), otherwise its next pass, then up to two after it.
    struct Line<Key: Hashable, Bus> {
        let key: Key
        let line: String
        let routeType: Int
        let headsign: String?
        /// The live bus shown, nil when only the timetable vouches for the line.
        let bus: Bus?
        let when: When
        /// When the bus or pass shown comes.
        let at: Date
        let later: [Later]
    }

    enum Order<Key> {
        /// Soonest first, as the backend orders a watched station's pushes.
        case soonest
        /// Starred lines, then lines with a live bus, then the timetable's,
        /// each soonest first.
        case starredFirst((Key) -> Bool)
    }

    /// Every key's line at `date`: its soonest live bus still worth showing,
    /// otherwise its next scheduled pass, then the two after it. A fresh bus
    /// is whole minutes, or a `countdown` for a Live Activity, which the
    /// system runs. The widget, the Live Activities and the app's station
    /// sheet all read their lines from here.
    static func lines<Key: Hashable, Bus>(
        live: [Keyed<Key, Bus>],
        scheduled: [Keyed<Key, Pass>],
        at date: Date,
        countsDown: Bool = false,
        order: Order<Key>,
        arrival: (Bus) -> Arrival
    ) -> [Line<Key, Bus>] {
        let trusted = live
            .compactMap { item -> Trusted<Key, Bus>? in
                let arrival = arrival(item.value)
                return when(arrival, at: date, countsDown: countsDown).map {
                    Trusted(key: item.key, bus: item.value, arrival: arrival, when: $0)
                }
            }
            .sorted { $0.arrival.arrival < $1.arrival.arrival }
        let buses = Dictionary(grouping: trusted, by: \.key)
        let upcoming = scheduled
            .filter { minutes(until: $0.value.at, from: date) >= 0 }
            .sorted { $0.value.at < $1.value.at }
        let passes = Dictionary(grouping: upcoming, by: \.key).mapValues { $0.map(\.value) }
        let liveLines = buses.compactMap { key, buses -> Line<Key, Bus>? in
            guard let next = buses.first, let last = buses.last else { return nil }
            return Line(
                key: key,
                line: next.arrival.line,
                routeType: next.arrival.routeType,
                headsign: next.arrival.headsign,
                bus: next.bus,
                when: next.when,
                at: next.arrival.arrival,
                later: later(
                    buses: buses.dropFirst().map { Later(at: $0.arrival.arrival, approximate: $0.when.isApproximate) },
                    passes: passes[key] ?? [],
                    lastBus: last.arrival.arrival
                )
            )
        }
        let scheduledLines = passes.compactMap { key, passes -> Line<Key, Bus>? in
            guard buses[key] == nil, let next = passes.first else { return nil }
            return Line(
                key: key,
                line: next.line,
                routeType: next.routeType,
                headsign: next.headsign,
                bus: nil,
                when: .scheduled(next.at, exact: next.exact),
                at: next.at,
                later: later(buses: [], passes: Array(passes.dropFirst()), lastBus: nil)
            )
        }
        return (liveLines + scheduledLines).sorted { order.places($0, before: $1) }
    }

    /// The station widget's rows: one per line one way, starred lines first.
    static func rows(
        live: [Arrival], scheduled: [Pass], at date: Date, limit: Int = 3, starred: Set<String> = []
    ) -> [Row] {
        let directions = lines(
            live: live.map { Keyed(key: $0.direction, value: $0) },
            scheduled: scheduled.map { Keyed(key: $0.direction, value: $0) },
            at: date,
            order: .starredFirst { starred.contains($0.line) },
            arrival: { $0 }
        )
        return directions.prefix(limit).map { Row($0) }
    }

    /// A watched station's rows: one per line, soonest first, counted down by
    /// the system, the way the backend pushes them so the two never disagree.
    static func watchRows(live: [Arrival], scheduled: [Pass], at date: Date, limit: Int = 3) -> [Row] {
        let watched = lines(
            live: live.map { Keyed(key: $0.line, value: $0) },
            scheduled: scheduled.map { Keyed(key: $0.line, value: $0) },
            at: date,
            countsDown: true,
            order: .soonest,
            arrival: { $0 }
        )
        return watched.prefix(limit).map { Row($0) }
    }

    /// The two buses after a line's next one: further live buses first, then
    /// passes clear of the last of them by `sameRun`, so a bus already shown
    /// doesn't come back as its own scheduled pass.
    private static func later(buses: [Later], passes: [Pass], lastBus: Date?) -> [Later] {
        let clear = passes
            .filter { pass in lastBus.map { pass.at.timeIntervalSince($0) > sameRun } ?? true }
            .map { Later(at: $0.at, approximate: !$0.exact) }
        return Array((buses + clear).prefix(2))
    }

    /// A live bus and a pass this close together are taken for the same run.
    static let sameRun: TimeInterval = 3 * 60

    private struct Trusted<Key, Bus> {
        let key: Key
        let bus: Bus
        let arrival: Arrival
        let when: When
    }

    /// What a live bus shows at `date`, nil once it's too old to trust or its
    /// time has gone by, when its line falls back on the timetable.
    static func when(_ arrival: Arrival, at date: Date, countsDown: Bool = false) -> When? {
        let age = date.timeIntervalSince(arrival.seenAt)
        return if age > Freshness.estimate || minutes(until: arrival.arrival, from: date) < 0 {
            nil
        } else if age > Freshness.countdown {
            .estimated(arrival.arrival)
        } else if countsDown {
            .countdown(to: arrival.arrival)
        } else {
            .minutes(minutes(until: arrival.arrival, from: date))
        }
    }

    /// One date per minute from `start`, so minutes turn into clock times and
    /// passes roll over without a reload.
    static func entryDates(from start: Date, count: Int = 120) -> [Date] {
        (0 ..< count).map { start.addingTimeInterval(Double($0) * 60) }
    }

    static func minutes(until arrival: Date, from date: Date) -> Int {
        Int((arrival.timeIntervalSince(date) / 60).rounded())
    }
}

extension StationCountdown.Arrival {
    /// A bus as the backend answered at `fetchedAt`: `etaMinutes` already
    /// counts from that answer, so the arrival is anchored on it; `positionAt`
    /// (epoch milliseconds), when the bus was seen, only says how far that
    /// estimate can be trusted.
    init(line: String, routeType: Int, etaMinutes: Int, positionAt: Double, fetchedAt: Date, headsign: String? = nil) {
        self.init(
            line: line,
            routeType: routeType,
            arrival: fetchedAt.addingTimeInterval(Double(etaMinutes) * 60),
            seenAt: min(fetchedAt, Date(epochMilliseconds: positionAt)),
            headsign: headsign
        )
    }
}

/// A line one way: the widget keeps one row for each.
private struct Direction: Hashable {
    let line: String
    let headsign: String?
}

private extension StationCountdown.Arrival {
    var direction: Direction {
        Direction(line: line, headsign: headsign)
    }
}

private extension StationCountdown.Pass {
    var direction: Direction {
        Direction(line: line, headsign: headsign)
    }
}

private extension StationCountdown.Order {
    func places<Bus>(_ line: StationCountdown.Line<Key, Bus>, before other: StationCountdown.Line<Key, Bus>) -> Bool {
        if case let .starredFirst(isStarred) = self {
            let (starred, otherStarred) = (isStarred(line.key), isStarred(other.key))
            if starred != otherStarred {
                return starred
            }
            if (line.bus == nil) != (other.bus == nil) {
                return line.bus != nil
            }
        }
        return line.at != other.at ? line.at < other.at : line.line < other.line
    }
}

private extension StationCountdown.Row {
    init(_ line: StationCountdown.Line<some Hashable, some Any>) {
        self.init(
            line: line.line, routeType: line.routeType, when: line.when, headsign: line.headsign, later: line.later
        )
    }
}

extension StationCountdown.When {
    /// What VoiceOver reads for it: "5 minutes", "about 22:58".
    var spoken: String {
        switch self {
        case let .minutes(minutes):
            if minutes <= 0 {
                String(localized: "arriving now")
            } else {
                String(localized: "\(minutes) minutes")
            }
        case let .countdown(arrival):
            StationCountdown.When.minutes(StationCountdown.minutes(until: arrival, from: .now)).spoken
        case let .estimated(date):
            String(localized: "about \(CityClock.string(date))")
        case let .scheduled(date, exact):
            if exact {
                String(localized: "scheduled at \(CityClock.string(date))")
            } else {
                String(localized: "scheduled at about \(CityClock.string(date))")
            }
        }
    }
}

extension StationCountdown.Later {
    /// What VoiceOver reads for it: "22:58", "about 22:58".
    var spoken: String {
        approximate ? String(localized: "about \(CityClock.string(at))") : CityClock.string(at)
    }
}
