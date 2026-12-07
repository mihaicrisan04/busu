@testable import Busu
import Foundation
import Testing

struct PositionAgeTests {
    private let fix = Date(timeIntervalSince1970: 1_800_000_000)

    @Test func countsSecondsThenMinutes() {
        #expect(PositionAge.text(seconds: 0) == "0s")
        #expect(PositionAge.text(seconds: 59) == "59s")
        #expect(PositionAge.text(seconds: 60) == "1m")
        #expect(PositionAge.text(seconds: 299) == "4m")
    }

    @Test func aFixFromTheFutureIsNew() {
        #expect(PositionAge.seconds(since: fix, now: fix.addingTimeInterval(-30)) == 0)
        #expect(PositionAge.seconds(since: fix, now: fix.addingTimeInterval(8.9)) == 8)
    }
}
