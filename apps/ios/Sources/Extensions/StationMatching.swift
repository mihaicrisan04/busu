import Foundation

/// A station as Search lists it: the stop it opens and the lines serving it.
struct StationResult: Identifiable, Equatable {
    let stop: PlainStop
    let lines: [ConnectingRoute]
    let foldedName: String

    var id: Int {
        stop.stopId
    }
}

/// A station row in Search's one list. A starred station also shows under
/// All stations, and a typed match moves between the live and the plain rows,
/// so the id carries the section: the list reuses a row by id alone.
/// `position` is the row's place in its section, for paging.
struct StationRow: Identifiable, Equatable {
    let id: String
    let position: Int
    let result: StationResult

    var stop: PlainStop {
        result.stop
    }

    static func rows(_ results: some Sequence<StationResult>, section: String) -> [StationRow] {
        results.enumerated().map { offset, result in
            StationRow(id: "\(section)-\(result.id)", position: offset, result: result)
        }
    }
}

/// A long station list is laid out a page at a time: the next page once a
/// row this close to the end of the current one shows.
enum StationPaging {
    static let pageSize = 30
    static let lookahead = 10

    static func limit(afterShowing position: Int, current: Int, total: Int) -> Int {
        guard current < total, position >= current - lookahead else { return current }
        return min(current + pageSize, total)
    }
}

/// Station search by name, case and diacritics aside: "cipa" finds
/// "P-ța Cipariu Sud", "mihai" finds "Piața Mihai Viteazul".
enum StationMatching {
    static func fold(_ text: String) -> String {
        text.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: nil)
    }

    /// Search the deduplicated A–Z list for every query word. Rank the first
    /// word by name prefix, then word prefix, then substring, keeping ties in order.
    static func filter(_ stations: [StationResult], query: String) -> [StationResult] {
        let words = fold(query).split(whereSeparator: \.isWhitespace).map(String.init)
        guard let first = words.first else { return [] }
        var prefixes: [StationResult] = []
        var wordStarts: [StationResult] = []
        var others: [StationResult] = []
        for station in stations {
            let name = station.foldedName
            guard words.allSatisfy({ name.contains($0) }) else { continue }
            if name.hasPrefix(first) {
                prefixes.append(station)
            } else if startsWord(first, in: name) {
                wordStarts.append(station)
            } else {
                others.append(station)
            }
        }
        return prefixes + wordStarts + others
    }

    private static func startsWord(_ prefix: String, in name: String) -> Bool {
        let words = name.split { !$0.isLetter && !$0.isNumber }
        return words.contains { $0.hasPrefix(prefix) }
    }

    /// Every stop, A to Z, for the list before a name is typed.
    static func sortedByName(_ stops: [PlainStop]) -> [PlainStop] {
        stops.sorted { $0.stopName.localizedStandardCompare($1.stopName) == .orderedAscending }
    }

    /// The matches as results. The feed lists a few places twice under one name
    /// (case or diacritics apart): stops sharing a name and the same lines
    /// become one result, the first one; same-named stops serving different
    /// lines stay apart, their chips tell them apart. Stops known to serve no
    /// line are dropped; stops whose lines haven't loaded yet stay.
    static func results(_ stops: [PlainStop], lines: [Int: [ConnectingRoute]]) -> [StationResult] {
        var seen = Set<String>()
        return stops.compactMap { stop in
            let served = lines[stop.stopId]
            if served?.isEmpty == true {
                return nil
            }
            let routeIds = served.map { $0.map(\.routeId).sorted().map(String.init).joined(separator: ",") } ?? "?"
            let foldedName = fold(stop.stopName)
            guard seen.insert("\(foldedName)|\(routeIds)").inserted else { return nil }
            let sorted = (served ?? []).sorted {
                $0.routeShortName.localizedStandardCompare($1.routeShortName) == .orderedAscending
            }
            return StationResult(stop: stop, lines: sorted, foldedName: foldedName)
        }
    }
}
