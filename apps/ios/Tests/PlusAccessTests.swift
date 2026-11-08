import Foundation
import Testing
@testable import Busu

struct PlusAccessTests {
    private let giftEndsAt = Date(timeIntervalSince1970: 1_800_000_000)
    private let day: TimeInterval = 86400

    private func access(_ entitlement: PlusEntitlement?, at now: Date) -> PlusAccess {
        PlusAccess(entitlement: entitlement, now: now, giftEndsAt: giftEndsAt)
    }

    private func yearly(until: Date, renews: Bool = true, billingIssue: Bool = false) -> PlusEntitlement {
        PlusEntitlement(plan: .yearly, expiresAt: until, willRenew: renews, billingIssue: billingIssue)
    }

    @Test func theGiftEndsOnMarch8InCluj() {
        // 00:00 in Bucharest, still on winter time (UTC+2)
        #expect(Plus.shippingGiftEndsAt == ISO8601DateFormatter().date(from: "2027-03-07T22:00:00Z"))
    }

    @Test func everyoneHasTheGiftUntilItEnds() {
        #expect(access(nil, at: giftEndsAt - 1) == .gift(until: giftEndsAt))
        #expect(access(nil, at: giftEndsAt) == .free)
        #expect(access(nil, at: giftEndsAt).isEntitled == false)
        #expect(access(nil, at: giftEndsAt - 1).hasPurchase == false)
    }

    @Test func aPurchaseShowsThroughTheGift() {
        let until = giftEndsAt + 300 * day
        let during = access(yearly(until: until), at: giftEndsAt - 10 * day)
        #expect(during == .subscribed(plan: .yearly, until: until, renews: true, inGrace: false))
        #expect(during.hasPurchase)
        #expect(during.analyticsValue == "yearly")
    }

    @Test func aLapsedSubscriptionFallsBackToTheGiftThenFree() {
        let lapsed = yearly(until: giftEndsAt - 20 * day, renews: false)
        #expect(access(lapsed, at: giftEndsAt - 10 * day) == .gift(until: giftEndsAt))
        let afterGift = yearly(until: giftEndsAt + 5 * day)
        #expect(access(afterGift, at: giftEndsAt + 6 * day) == .free)
    }

    @Test func billingGraceKeepsAccess() {
        let grace = yearly(until: giftEndsAt + 16 * day, renews: false, billingIssue: true)
        #expect(access(grace, at: giftEndsAt + day) == .subscribed(plan: .yearly, until: giftEndsAt + 16 * day, renews: false, inGrace: true))
    }

    @Test func lifetimeNeverEnds() {
        let lifetime = PlusEntitlement(plan: .lifetime, expiresAt: nil, willRenew: false, billingIssue: false)
        #expect(access(lifetime, at: giftEndsAt + 3650 * day) == .lifetime)
        #expect(access(lifetime, at: giftEndsAt).analyticsValue == "lifetime")
    }

    @Test func analyticsValues() {
        #expect(access(nil, at: giftEndsAt - 1).analyticsValue == "gift")
        #expect(access(nil, at: giftEndsAt).analyticsValue == "free")
        let monthly = PlusEntitlement(plan: .monthly, expiresAt: giftEndsAt + day, willRenew: true, billingIssue: false)
        #expect(access(monthly, at: giftEndsAt).analyticsValue == "monthly")
    }

    @Test func theShippingGiftEndsAtMidnightInCluj() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Bucharest")!
        let parts = calendar.dateComponents([.hour, .minute, .weekday], from: Plus.shippingGiftEndsAt)
        #expect(parts.hour == 0 && parts.minute == 0)
        #expect(parts.weekday == 2) // a Monday
    }
}
