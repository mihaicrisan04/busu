import Foundation
import Testing
@testable import Busu

struct DepartureBoardTests {
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Bucharest")!
        return calendar
    }()

    /// Weekdays through the afternoon, two Saturday runs, nothing on Sunday.
    private let terminal = WidgetTimetable.Terminal(name: "Disp. Zorilor", departures: [
        "lv": ["05:00", "14:12", "14:18", "14:24", "14:30", "22:46"],
        "s": ["06:00", "06:30"],
        "d": []
    ])

    /// 2026-10-29 is a Thursday, 2026-11-01 a Sunday.
    private func date(_ day: Int, _ hour: Int, _ minute: Int, _ second: Int = 0, month: Int = 10) -> Date {
        calendar.date(from: DateComponents(year: 2026, month: month, day: day, hour: hour, minute: minute, second: second))!
    }

    private func texts(_ departures: [Departure]) -> [String] {
        departures.map(\.text)
    }

    @Test func showsTheBusThatLeftThenTheNextOnes() {
        let board = DepartureBoard(terminal: terminal, at: date(29, 14, 16), rows: 4, calendar: calendar)
        #expect(board.departed?.text == "14:12")
        #expect(texts(board.upcoming) == ["14:18", "14:24", "14:30"])
    }

    @Test func aBusStaysNextThroughItsOwnMinute() {
        let board = DepartureBoard(terminal: terminal, at: date(29, 14, 18, 40), rows: 4, calendar: calendar)
        #expect(board.departed?.text == "14:12")
        #expect(board.upcoming.first?.text == "14:18")
    }

    @Test func beforeTheFirstBusEveryRowIsUpcoming() {
        let board = DepartureBoard(terminal: terminal, at: date(29, 4, 0), rows: 4, calendar: calendar)
        #expect(board.departed == nil)
        #expect(texts(board.upcoming) == ["05:00", "14:12", "14:18", "14:24"])
    }

    @Test func afterTheLastBusItShowsTheNextServiceDay() {
        let friday = DepartureBoard(terminal: terminal, at: date(30, 23, 0), rows: 4, calendar: calendar)
        #expect(friday.departed?.text == "22:46")
        #expect(texts(friday.upcoming) == ["06:00", "06:30"])
    }

    @Test func aDayWithoutServiceStaysEmpty() {
        let sunday = DepartureBoard(terminal: terminal, at: date(1, 10, 0, month: 11), rows: 4, calendar: calendar)
        #expect(sunday.departed == nil)
        #expect(sunday.upcoming.isEmpty)
    }

    @Test func changesAMinuteAfterEachDeparture() {
        let changes = DepartureBoard.changes(for: terminal, from: date(29, 14, 16), to: date(29, 14, 31), calendar: calendar)
        #expect(changes == [date(29, 14, 19), date(29, 14, 25), date(29, 14, 31)])
    }

    @Test func changesAtMidnightForTheNewServiceDay() {
        let changes = DepartureBoard.changes(for: terminal, from: date(29, 22, 0), to: date(30, 0, 30), calendar: calendar)
        #expect(changes == [date(29, 22, 47), date(30, 0, 0)])
    }
}

struct TerminalNameTests {
    @Test(arguments: [
        ("Disp. Zorilor", "Zorilor"),
        ("Disp. IRA", "IRA"),
        ("P-ta Garii Noi", "P-ța Garii Noi"),
        ("P-ta. Agroalimentara IRA", "P-ța Agroalimentara IRA"),
        ("M-Primaria Dezmir Pl.", "Primaria Dezmir"),
        ("M-Scoala Suceagu Pl", "Scoala Suceagu"),
        ("EMERSON", "Emerson"),
        ("Snagov Nord", "Snagov Nord"),
    ])
    func display(raw: String, expected: String) {
        #expect(TerminalName.display(raw) == expected)
    }
}

struct WidgetTimetableTests {
    @Test func pickerListsFavouritesFirstThenLinesInNaturalOrder() {
        let lines = ["9", "35", "24B", "2"].map { WidgetTimetable.Line(shortName: $0, terminals: []) }
        let timetable = WidgetTimetable(updatedAt: Date(), lines: lines, favorites: ["35"])
        #expect(timetable.pickerOrder.map(\.shortName) == ["35", "2", "9", "24B"])
    }

    @Test func unpickedSlotsTakeTheNextFavouriteNotAlreadyShown() {
        let lines = ["9", "35", "24B", "2"].map { WidgetTimetable.Line(shortName: $0, terminals: []) }
        let timetable = WidgetTimetable(updatedAt: Date(), lines: lines, favorites: ["35", "9", "2"])
        #expect(timetable.lines(picked: [nil, "35", nil, nil]).map(\.shortName) == ["9", "35", "2"])
    }

    @Test func withoutFavouritesTheDefaultLineFillsTheFirstSlot() {
        let lines = ["9", "25", "35"].map { WidgetTimetable.Line(shortName: $0, terminals: []) }
        let timetable = WidgetTimetable(updatedAt: Date(), lines: lines)
        #expect(timetable.lines(picked: [nil, nil]).map(\.shortName) == ["25"])
        #expect(timetable.lines(picked: ["25", nil]).map(\.shortName) == ["25"])
    }
}
