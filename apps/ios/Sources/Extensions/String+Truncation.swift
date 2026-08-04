import Foundation

extension String {
    /// Tail-truncates to at most `limit` characters ("Long start na…") — headsigns
    /// are destination names, so the front is the readable part. Returns `self`
    /// unchanged when it already fits. Grapheme-aware (handles diacritics).
    func truncated(to limit: Int, ellipsis: String = "…") -> String {
        guard limit > 0, count > limit else { return self }
        let budget = max(limit - ellipsis.count, 1)
        return prefix(budget).trimmingCharacters(in: .whitespaces) + ellipsis
    }
}
