import Foundation

extension String {
    /// Middle-truncates to at most `limit` characters, keeping the start and end
    /// with an ellipsis between them ("Long start na…ng end name") — so both the
    /// origin-ish prefix and the destination-ish suffix stay readable. Returns
    /// `self` unchanged when it already fits. Grapheme-aware (handles diacritics).
    func middleTruncated(to limit: Int, ellipsis: String = "…") -> String {
        guard limit > 0, count > limit else { return self }
        let budget = max(limit - ellipsis.count, 1)
        let headCount = (budget + 1) / 2 // bias the extra character to the head
        let tailCount = budget - headCount
        let head = prefix(headCount).trimmingCharacters(in: .whitespaces)
        let tail = tailCount > 0 ? suffix(tailCount).trimmingCharacters(in: .whitespaces) : ""
        return head + ellipsis + tail
    }
}
