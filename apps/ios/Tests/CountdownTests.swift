import Foundation
import Testing
@testable import Busu

struct CountdownTests {
    @Test(arguments: [
        (0, "minute"),
        (1, "minut"),
        (2, "minute"),
        (19, "minute"),
        (20, "de minute"),
        (21, "de minute"),
        (101, "minute"),
    ])
    func romanianUnit(minutes: Int, expected: String) {
        #expect(Countdown.unit(minutes, locale: Locale(identifier: "ro")) == expected)
    }

    @Test(arguments: [(0, "minutes"), (1, "minute"), (2, "minutes"), (20, "minutes")])
    func englishUnit(minutes: Int, expected: String) {
        #expect(Countdown.unit(minutes, locale: Locale(identifier: "en")) == expected)
    }

    @Test func underAnHourSplitsValueAndUnit() {
        let parts = Countdown.parts(20, locale: Locale(identifier: "ro"))
        #expect(parts.value == "20")
        #expect(parts.unit == "de minute")
    }

    @Test func fromAnHourCarriesTheUnitInline() {
        let parts = Countdown.parts(125)
        #expect(parts.value == "2h05")
        #expect(parts.unit == nil)
    }
}
