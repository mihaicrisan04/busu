import Foundation

/// Cluj's facts in one place (BUSU-17): a second city replaces this, not the
/// screens that read it.
enum City {
    static let timeZone = TimeZone(identifier: "Europe/Bucharest")!
    /// One CTP trip, in lei.
    static let ticketPrice: Decimal = 3.5
}
