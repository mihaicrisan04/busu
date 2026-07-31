import Foundation

/// Fuzzy, order-independent line matching shared by the Search and Schedules
/// tabs — typing "31M" finds "M31".
enum RouteMatching {
    /// Routes whose short name contains every query character (any order),
    /// ranked by relevance then natural order. Empty query → input unchanged.
    static func filter(_ routes: [LocalRoute], query: String) -> [LocalRoute] {
        let q = query.uppercased().trimmingCharacters(in: .whitespaces)
        guard !q.isEmpty else { return routes }
        return routes
            .filter { containsChars(of: q, in: $0.shortName.uppercased()) }
            .sorted {
                let (a, b) = ($0.shortName.uppercased(), $1.shortName.uppercased())
                let (ra, rb) = (relevance(a, q), relevance(b, q))
                if ra != rb {
                    return ra < rb
                }
                return $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending
            }
    }

    /// True when every character of `query` (with multiplicity) appears in
    /// `name`, regardless of order — so "31M" matches "M31".
    static func containsChars(of query: String, in name: String) -> Bool {
        var counts: [Character: Int] = [:]
        for c in name {
            counts[c, default: 0] += 1
        }
        for c in query {
            guard let remaining = counts[c], remaining > 0 else { return false }
            counts[c] = remaining - 1
        }
        return true
    }

    /// Lower is better: exact, then prefix, then same-length (anagram), then else.
    static func relevance(_ name: String, _ query: String) -> Int {
        if name == query {
            return 0
        }
        if name.hasPrefix(query) {
            return 1
        }
        if name.count == query.count {
            return 2
        }
        return 3
    }
}
