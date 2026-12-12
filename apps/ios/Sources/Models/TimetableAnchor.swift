import Foundation

/// The wheels-only timetable's rules, kept out of the views so they can be
/// tested: where a drum rests and which way a day switch spins it.
enum TimetableAnchor {
    /// Where a drum lands for `anchor`: the first departure at or after it, the
    /// last one once the anchor is past the day's end, nil for an empty day.
    /// The rider keeps the time of day across days ("the 18:00 bus on Saturday").
    static func landingIndex(in departures: [Departure], anchor: Int) -> Int? {
        guard !departures.isEmpty else { return nil }
        return min(firstIndex(in: departures, atOrAfter: anchor), departures.count - 1)
    }

    /// Today's next departure, nil once the day's last one has left.
    static func nextIndex(in departures: [Departure], now: Int) -> Int? {
        let index = firstIndex(in: departures, atOrAfter: now)
        return index < departures.count ? index : nil
    }

    /// Where a drum following now rests today: the next departure, or the
    /// last one once every departure has left. Nil only for an empty day.
    static func nowIndex(in departures: [Departure], now: Int) -> Int? {
        nextIndex(in: departures, now: now) ?? departures.indices.last
    }

    /// Where a drum rests. An anchored drum lands on its anchor. One that
    /// follows now rests on `nowIndex` today, and on another day lands where
    /// today's next departure would.
    static func restingIndex(
        in departures: [Departure],
        anchor: Int?,
        isToday: Bool,
        now: Int,
        todayNext: Int?
    ) -> Int? {
        if let anchor {
            return landingIndex(in: departures, anchor: anchor)
        }
        return isToday
            ? nowIndex(in: departures, now: now)
            : landingIndex(in: departures, anchor: todayNext ?? now)
    }

    /// A drum's VoiceOver value: "Saturday, 09:50", then that the day is done
    /// when it rests on a last departure that has left; or that the day has none.
    static func spokenValue(day: ServiceDay, departure: Departure?, dayIsDone: Bool = false) -> String {
        let noMore = String(localized: "No more departures")
        guard let departure else { return noMore }
        let value = String(localized: "\(day.shortLabel), \(departure.text)")
        return dayIsDone ? "\(value), \(noMore)" : value
    }

    private static func firstIndex(in departures: [Departure], atOrAfter minute: Int) -> Int {
        var low = 0
        var high = departures.count
        while low < high {
            let mid = (low + high) / 2
            if departures[mid].serviceMinute < minute {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low
    }
}

/// Which way the drums turn on a day switch: Mon–Fri, Saturday, Sunday in that
/// order, no wrap.
enum DaySpin: Equatable {
    case forward
    case backward

    init?(from old: ServiceDay, to new: ServiceDay) {
        if new > old {
            self = .forward
        } else if new < old {
            self = .backward
        } else {
            return nil
        }
    }

    /// Strip travel in rows: a later day's rows rise from below.
    var travel: Double {
        self == .forward ? Double(DayStrip.rows) : -Double(DayStrip.rows)
    }
}

/// What a drum draws while a day switch is in flight: the old day's visible
/// rows leaving and the new day's arriving, a drum's height apart, under one
/// animated offset. Rows sit at strip indices; a row shows in slot
/// `index − offset`, slot 1 being the resting row, and a day fades as the
/// offset moves away from it. Rapid taps retarget from where the strip is
/// drawn: the newest day lands a drum's height past every day still showing in
/// the direction of travel, so a reversal never swaps rows that are on
/// screen, and the offset keeps its velocity on the way.
struct DayStrip: Equatable {
    /// Rows a drum shows: one above the resting row, four below.
    static let rows = 6
    /// The most groups (days) kept in flight: 18 rows.
    static let maxGroups = 3
    /// A day this faint ahead of the drum is dropped rather than passed through.
    static let faint = 0.15

    enum Row: Equatable {
        case departure(Departure, isPast: Bool)
        /// The day is done for this direction.
        case dash
    }

    /// One day's rows.
    struct Group: Equatable, Identifiable {
        let id: Int
        /// Strip index of the group's top row (fractional when frozen mid-flick).
        let base: Double
        /// The offset at which the group is fully opaque; it fades over a drum's height.
        let fadeCenter: Double
        /// Top to bottom, resting −1 … +4; nil where the day has no row.
        let rows: [Row?]
        /// Departures travel with the offset; a dash, or a reduced-motion
        /// crossfade, stays in place and only fades.
        let moves: Bool

        func slot(ofRow index: Int, offset: Double) -> Double {
            moves ? base + Double(index) - offset : Double(index)
        }

        func alpha(at offset: Double) -> Double {
            max(0, 1 - abs(offset - fadeCenter) / Double(DayStrip.rows))
        }
    }

    private(set) var groups: [Group] = []
    /// Where the offset rests, or is headed.
    private(set) var target: Double = 0
    private var nextId = 0

    var isSpinning: Bool {
        !groups.isEmpty
    }

    /// The rows around `resting`, as the drum shows them.
    static func window(_ departures: [Departure], resting: Int, dimBefore: Int?) -> [Row?] {
        (resting - 1 ..< resting - 1 + rows).map { index in
            guard departures.indices.contains(index) else { return nil }
            let departure = departures[index]
            return .departure(departure, isPast: dimBefore.map { departure.serviceMinute < $0 } ?? false)
        }
    }

    static let dash: [Row?] = (0 ..< rows).map { $0 == 1 ? .dash : nil }
    static let empty: [Row?] = Array(repeating: nil, count: rows)

    /// Starts a switch, or retargets one in flight. `current` is what the
    /// idle drum shows, `drift` how far (in rows, ±0.5) a flick left it off
    /// its resting row, `drawn` the offset on screen right now. `spin` nil
    /// crossfades in place (Reduce Motion).
    mutating func spin(_ spin: DaySpin?, from current: [Row?], drift: Double, to next: [Row?], drawn: Double) {
        let here = groups.isEmpty ? target : drawn
        if groups.isEmpty {
            add(base: target - drift, center: target, rows: current, spin: spin)
        }
        guard let spin else {
            target += Double(Self.rows)
            add(base: target, center: target, rows: next, spin: nil)
            return
        }
        let isAhead = { (center: Double) in spin == .forward ? center > here : center < here }
        let ahead = groups.filter { isAhead($0.fadeCenter) }
            .sorted { abs($0.fadeCenter - here) < abs($1.fadeCenter - here) }
        if let same = ahead.first(where: { $0.rows == next }) {
            target = same.fadeCenter
            return
        }
        groups.removeAll { isAhead($0.fadeCenter) && $0.alpha(at: here) < Self.faint }
        let centers = groups.map(\.fadeCenter).filter(isAhead) + [here]
        target = spin == .forward ? centers.max()! + spin.travel : centers.min()! + spin.travel
        add(base: target, center: target, rows: next, spin: spin)
        while groups.count > Self.maxGroups,
              let faintest = groups.dropLast().min(by: { $0.alpha(at: here) < $1.alpha(at: here) }) {
            groups.removeAll { $0.id == faintest.id }
        }
    }

    /// The switch landed: the drum shows its scroll view again.
    mutating func settle() {
        groups = []
    }

    private mutating func add(base: Double, center: Double, rows: [Row?], spin: DaySpin?) {
        let moves = spin != nil && rows.contains {
            if case .departure = $0 {
                true
            } else {
                false
            }
        }
        groups.append(Group(id: nextId, base: base, fadeCenter: center, rows: rows, moves: moves))
        nextId += 1
    }
}

/// A line's timetable parsed once per schedule: departures per day and
/// direction.
struct TimetableIndex {
    private let days: [ServiceDay: (inbound: [Departure], outbound: [Departure])]

    init(_ schedule: [PlainSchedule]) {
        var days: [ServiceDay: (inbound: [Departure], outbound: [Departure])] = [:]
        for row in schedule {
            guard let day = ServiceDay(rawValue: row.serviceDay) else { continue }
            days[day] = (row.inDepartures.departures, row.outDepartures.departures)
        }
        self.days = days
    }

    func runs(on day: ServiceDay) -> Bool {
        days[day] != nil
    }

    /// The same orientation as `PlainSchedule.departures(directionId:)`: 0 is
    /// `in`, 1 is `out`, optionally falling back to the non-empty column.
    func departures(on day: ServiceDay, direction: Int, fallingBack: Bool) -> [Departure] {
        guard let lists = days[day] else { return [] }
        let primary = direction == 1 ? lists.outbound : lists.inbound
        let fallback = direction == 1 ? lists.inbound : lists.outbound
        return primary.isEmpty && fallingBack ? fallback : primary
    }
}
