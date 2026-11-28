import Foundation
import Testing
@testable import Busu

struct PlusOfferTests {
    /// Formats without rounding, so the test sees the month exactly as the offer rounds it.
    private func product(_ plan: PlusPlan, _ price: String) -> PlusProduct {
        PlusProduct(plan: plan, displayPrice: price, price: Decimal(string: price)!, format: { "\($0)" })
    }

    @Test(arguments: [("79.99", "6.67"), ("49.99", "4.17")])
    func aMonthOfTheYearlyPlanRoundsHalfUpToTheCentLikeAndroid(yearly: String, month: String) {
        let offer = PlusOffer.offers(from: [product(.monthly, "9.99"), product(.yearly, yearly)]).first
        #expect(offer?.plan == .yearly)
        #expect(offer?.pricePerMonth == month)
    }

    @Test func aYearAtFiveMonthsOfMonthlyReadsTwelveForThePriceOfFive() {
        let offer = PlusOffer.offers(from: [product(.monthly, "9.99"), product(.yearly, "49.99")]).first
        #expect(offer?.monthsOfMonthly == 5)
        #expect(offer?.savingsPercent == 58)
    }

    @Test(arguments: ["54.00", "45.00"])
    func aYearBetweenWholeMonthsHidesThePriceOfMonths(yearly: String) {
        let offer = PlusOffer.offers(from: [product(.monthly, "9.99"), product(.yearly, yearly)]).first
        #expect(offer?.plan == .yearly)
        #expect(offer?.monthsOfMonthly == nil)
    }
}
