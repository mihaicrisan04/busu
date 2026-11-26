import Foundation
import Testing
@testable import Busu

struct TicketCountTests {
    private func count(_ perMonth: String, ticket: String = "3.5") -> TicketCount {
        TicketCount(perMonth: Decimal(string: perMonth)!, ticketPrice: Decimal(string: ticket)!)!
    }

    @Test func theYearlyPlanIsAboutOneAndAQuarterTickets() {
        let tickets = count("4.17")
        #expect(tickets.whole == 1)
        #expect(abs(tickets.share - 0.191) < 0.001)
        #expect(tickets.glyphs == "1¼")
        #expect(tickets.isAboutOne == false)
        #expect(tickets.shares.count == 2)
    }

    @Test func theTicketPriceIsCluj() {
        #expect(TicketCount(perMonth: Decimal(string: "4.17")!) == count("4.17", ticket: "3.5"))
    }

    @Test func anExactTicketDrawsNoPartialOne() {
        let tickets = count("3.5")
        #expect(tickets.shares == [1])
        #expect(tickets.glyphs == "1")
        #expect(tickets.isAboutOne)
    }

    @Test func aSliverRoundsToTheNearestWholeTicket() {
        #expect(count("3.6").shares == [1])
        #expect(count("6.9").shares == [1, 1])
        #expect(count("6.9").glyphs == "2")
    }

    @Test func lessThanATicketIsJustTheFraction() {
        let tickets = count("2.6")
        #expect(tickets.shares.count == 1)
        #expect(tickets.glyphs == "¾")
        #expect(tickets.isAboutOne)
    }

    @Test func labelsRoundToFriendlyFractions() {
        #expect(count("5.25").glyphs == "1½")
        #expect(count("4.67").glyphs == "1⅓")
        #expect(count("5.83").glyphs == "1⅔")
    }

    @Test func noPriceNoTickets() {
        #expect(TicketCount(perMonth: 0) == nil)
        #expect(TicketCount(perMonth: 4, ticketPrice: 0) == nil)
    }
}
