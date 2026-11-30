import Foundation

/// The wheels-only timetable's rules, kept out of the views so they can be
/// tested: where a drum rests, which way a day switch spins it, and how the
/// hour rail maps minutes to points.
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

    /// Whole hours between two minutes, each one a haptic while scrubbing.
    static func hourCrossings(from start: Int, to end: Int) -> Int {
        abs(end / 60 - start / 60)
    }

    /// The next (`step` 1) or previous (-1) whole hour from `minute`, for the
    /// rail's VoiceOver adjust: 18:15 goes to 19:00 or 18:00, 18:00 to 17:00.
    static func wholeHour(from minute: Int, step: Int) -> Int {
        step > 0 ? (minute / 60 + 1) * 60 : max(minute - 1, 0) / 60 * 60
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

/// The hour rail's span: whole hours from the line's first departure to its
/// last, across every day and both directions, so the labels never move on a
/// day switch. Hours count through the service day, so a night line's
/// 01:10 sits at hour 25.
struct RailRange: Equatable {
    static let minimumHours = 6
    private static let lastHour = ServiceClock.dayEndMinutes / 60

    let startHour: Int
    let endHour: Int

    init(startHour: Int, endHour: Int) {
        var start = max(startHour, 0)
        var end = min(max(endHour, start + 1), Self.lastHour)
        if end - start < Self.minimumHours {
            // a short day grows towards the morning rather than past midnight
            end = min(start + Self.minimumHours, max(end, 24))
            start = max(end - Self.minimumHours, 0)
        }
        self.startHour = start
        self.endHour = end
    }

    init(minutes: some Sequence<Int>) {
        var first = Int.max
        var last = Int.min
        for minute in minutes {
            first = min(first, minute)
            last = max(last, minute)
        }
        guard first <= last else {
            self.init(startHour: 5, endHour: 23)
            return
        }
        self.init(startHour: first / 60, endHour: (last + 59) / 60)
    }

    var minutes: ClosedRange<Int> {
        startHour * 60 ... endHour * 60
    }

    private var span: Double {
        Double((endHour - startHour) * 60)
    }

    func x(for minute: Int, width: CGFloat) -> CGFloat {
        CGFloat(Double(minute - minutes.lowerBound) / span) * width
    }

    func minute(at offset: CGFloat, width: CGFloat) -> Int {
        guard width > 0 else { return minutes.lowerBound }
        let raw = Double(minutes.lowerBound) + Double(offset / width) * span
        return min(max(Int(raw.rounded()), minutes.lowerBound), minutes.upperBound)
    }

    /// Hours to label, every `stride` hours on hours divisible by it, inside
    /// the ends so no label hangs off the rail.
    func labelHours(every stride: Int) -> [Int] {
        (startHour + 1 ..< endHour).filter { $0 % stride == 0 }
    }
}

/// What a drum draws while a day switch is in flight: the old day's visible
/// rows leaving and the new day's arriving, five rows apart, under one
/// animated offset. Rows sit at strip indices; a row shows in slot
/// `index − offset`, slot 1 being the resting row, and a day fades as the
/// offset moves away from it. Rapid taps retarget from where the strip is
/// drawn: the newest day lands five rows past every day still showing in
/// the direction of travel, so a reversal never swaps rows that are on
/// screen, and the offset keeps its velocity on the way.
struct DayStrip: Equatable {
    /// Rows a drum shows: one above the resting row, three below.
    static let rows = 5
    /// The most groups (days) kept in flight: 15 rows.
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
        /// The offset at which the group is fully opaque; it fades over five rows.
        let fadeCenter: Double
        /// Top to bottom, resting −1 … +3; nil where the day has no row.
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
/// direction, and the rail's range.
struct TimetableIndex {
    private let days: [ServiceDay: (inbound: [Departure], outbound: [Departure])]
    let rail: RailRange

    init(_ schedule: [PlainSchedule]) {
        var days: [ServiceDay: (inbound: [Departure], outbound: [Departure])] = [:]
        for row in schedule {
            guard let day = ServiceDay(rawValue: row.serviceDay) else { continue }
            days[day] = (row.inDepartures.departures, row.outDepartures.departures)
        }
        self.days = days
        rail = RailRange(minutes: days.values.flatMap { ($0.inbound + $0.outbound).map(\.serviceMinute) })
    }

    func runs(on day: ServiceDay) -> Bool {
        days[day] != nil
    }

    /// The same orientation as `PlainSchedule.departures(directionId:fallingBack:)`:
    /// 0 is `in`, 1 is `out`, optionally falling back to the non-empty column.
    func departures(on day: ServiceDay, direction: Int, fallingBack: Bool) -> [Departure] {
        guard let lists = days[day] else { return [] }
        let primary = direction == 1 ? lists.outbound : lists.inbound
        let fallback = direction == 1 ? lists.inbound : lists.outbound
        return primary.isEmpty && fallingBack ? fallback : primary
    }
}
