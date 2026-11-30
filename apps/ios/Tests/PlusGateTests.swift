import Foundation
import Testing
import WidgetKit
@testable import Busu

/// Widgets and Live Activities lock when the gift ends, for non-buyers only (BUSU-122).
struct PlusGateTests {
    private let giftEndsAt = Date(timeIntervalSince1970: 1_800_000_000)
    private let minute: TimeInterval = 60
    private let day: TimeInterval = 86400

    private func gate(_ entitlement: PlusEntitlement? = nil) -> PlusGate {
        PlusGate(entitlement: entitlement, giftEndsAt: giftEndsAt)
    }

    private func yearly(until: Date) -> PlusEntitlement {
        PlusEntitlement(plan: .yearly, expiresAt: until, willRenew: true, billingIssue: false)
    }

    private let lifetime = PlusEntitlement(plan: .lifetime, expiresAt: nil, willRenew: false, billingIssue: false)

    /// Every minute for an hour from `start`, like a timeline's entries.
    private func everyMinute(from start: Date) -> [Date] {
        (0 ..< 60).map { start + Double($0) * minute }
    }

    @Test func accessFlipsTheMomentTheGiftEnds() {
        #expect(PlusAccess.nextChange(entitlement: nil, after: giftEndsAt - day, giftEndsAt: giftEndsAt) == giftEndsAt)
        #expect(gate().isLocked(at: giftEndsAt - 1) == false)
        #expect(gate().isLocked(at: giftEndsAt))
        // nothing left to change for a non-buyer after it
        #expect(PlusAccess.nextChange(entitlement: nil, after: giftEndsAt, giftEndsAt: giftEndsAt) == nil)
    }

    @Test func aSubscriptionFlipsAccessWhenItRunsOut() {
        let until = giftEndsAt + 30 * day
        #expect(PlusAccess.nextChange(entitlement: yearly(until: until), after: giftEndsAt + day, giftEndsAt: giftEndsAt) == until)
        #expect(gate(yearly(until: until)).isLocked(at: until - 1) == false)
        #expect(gate(yearly(until: until)).isLocked(at: until))
        // a subscription ending first leaves the gift's end next
        let early = yearly(until: giftEndsAt - 10 * day)
        #expect(PlusAccess.nextChange(entitlement: early, after: giftEndsAt - 20 * day, giftEndsAt: giftEndsAt) == early.expiresAt)
        #expect(PlusAccess.nextChange(entitlement: early, after: giftEndsAt - 5 * day, giftEndsAt: giftEndsAt) == giftEndsAt)
    }

    @Test func buyersNeverLock() {
        #expect(PlusAccess.nextChange(entitlement: lifetime, after: giftEndsAt - day, giftEndsAt: giftEndsAt) == nil)
        #expect(gate(lifetime).isLocked(at: giftEndsAt + 3650 * day) == false)
        #expect(gate(yearly(until: giftEndsAt + 300 * day)).isLocked(at: giftEndsAt + day) == false)
    }

    @Test func aTimelineAcrossTheGiftsEndGetsAnEntryRightThenAndStops() {
        let now = giftEndsAt - 10.5 * minute
        let dates = gate().entryDates(everyMinute(from: now))
        #expect(dates.last == giftEndsAt)
        #expect(dates.filter { $0 >= giftEndsAt } == [giftEndsAt])
        #expect(dates.dropLast().allSatisfy { $0 < giftEndsAt })
        #expect(dates.count == 12)
    }

    @Test func aTimelineBeforeTheGiftsEndIsLeftAlone() {
        let dates = everyMinute(from: giftEndsAt - 5 * day)
        #expect(gate().entryDates(dates) == dates)
    }

    @Test func aLockedTimelineIsOneEntry() {
        let now = giftEndsAt + day
        #expect(gate().entryDates(everyMinute(from: now)) == [now])
    }

    @Test func aBuyersTimelineAcrossTheGiftsEndIsLeftAlone() {
        let dates = everyMinute(from: giftEndsAt - 10.5 * minute)
        #expect(gate(lifetime).entryDates(dates) == dates)
    }

    @Test func theWidgetsLastEntryIsLockedAtTheGiftsEnd() throws {
        let sources = BoardSource.samples(shape: [2])
        let now = giftEndsAt - 10.5 * minute
        let gate = gate()
        let entries = BoardEntry.entries(
            sources: sources, dates: gate.entryDates(everyMinute(from: now)), family: .systemMedium, gate: gate
        )
        let last = try #require(entries.last)
        #expect(last.date == giftEndsAt)
        guard case let .locked(setup) = last.content else {
            Issue.record("expected the entry at the gift's end to be locked")
            return
        }
        #expect(setup.title == "25 · Clăbucet · Snagov Nord")
        #expect(entries.dropLast().allSatisfy {
            if case .lines = $0.content {
                return true
            }
            return false
        })
    }

    @Test func aLockedWidgetKeepsItsSetup() {
        let one = BoardEntry.Setup(BoardSource.samples(shape: [1]))
        #expect(one.title == "25 · Clăbucet")
        #expect(one.shortTitle == "25 · Clăbucet")
        let four = BoardEntry.Setup(BoardSource.samples(shape: [2, 2, 2, 2]))
        #expect(four.title == "25 · 35 · 24B · 9")
        #expect(four.shortTitle == "25")
    }

    @Test func aLiveActivityShowsLockedWhenEndedSoOrStaleWithoutBusuPlus() {
        let state = FollowAttributes.ContentState(
            arrivesAt: UnixTime(giftEndsAt + 5 * minute), atStation: false, updatedAt: UnixTime(giftEndsAt - minute)
        )
        let after = giftEndsAt + minute
        #expect(state.showsLocked(isStale: true, gate: gate(), at: after))
        #expect(state.showsLocked(isStale: false, gate: gate(), at: after) == false)
        #expect(state.showsLocked(isStale: true, gate: gate(), at: giftEndsAt - 1) == false)
        #expect(state.showsLocked(isStale: true, gate: gate(lifetime), at: after) == false)
        // a subscription that looks lapsed may be renewing
        let lapsed = gate(yearly(until: giftEndsAt))
        #expect(state.showsLocked(isStale: true, gate: lapsed, at: after) == false)
        var ended = state
        ended.locked = true
        #expect(ended.showsLocked(isStale: false, gate: gate(lifetime), at: after))
    }

    @Test func storeProductsMapToPlans() {
        #expect(PlusPlan(productID: "com.mihaicrisan.busucluj.yearly") == .yearly)
        #expect(PlusPlan(productID: "com.mihaicrisan.busucluj.monthly") == .monthly)
        #expect(PlusPlan(productID: "com.mihaicrisan.busucluj.lifetime") == .lifetime)
        #expect(PlusPlan(productID: "com.mihaicrisan.busucluj.tip") == nil)
        // RevenueCat's Test Store ids
        #expect(PlusPlan(productID: "yearly") == .yearly)
    }

    @Test func plusLinksSayWhereTheyreFromAndWhichPage() throws {
        let url = PlusLink.url(page: .lockScreen, trigger: .liveActivity)
        #expect(url.host() == "plus")
        #expect(PlusLink.page(in: url) == .lockScreen)
        #expect(PlusLink.trigger(in: url) == .liveActivity)
        #expect(PlusLink.trigger(in: PlusLink.url(page: .widgets, trigger: .widget)) == .widget)
        let bare = try #require(URL(string: "busu://plus"))
        #expect(PlusLink.page(in: bare) == nil)
        #expect(PlusLink.trigger(in: bare) == nil)
    }

    @Test(arguments: [PlusLink.Page.station, .widgets, .lockScreen, .stationWatch])
    func everyPlusLinkPageRoundTrips(page: PlusLink.Page) {
        #expect(PlusLink.page(in: PlusLink.url(page: page, trigger: .widget)) == page)
    }

    @Test func aWatchedStationsLinkSaysLive() {
        #expect(PlusLink.url(page: .stationWatch, trigger: .liveActivity).absoluteString.contains("page=live"))
    }

    @Test func eachLinkPageOpensItsHeroSlideAndAnyOtherOpensYourStation() throws {
        #expect(PlusHeroSlide(page: .station) == .station)
        #expect(PlusHeroSlide(page: .widgets) == .widgets)
        #expect(PlusHeroSlide(page: .lockScreen) == .lockScreen)
        #expect(PlusHeroSlide(page: .stationWatch) == .stationWatch)
        #expect(PlusHeroSlide(page: nil) == .station)
        let unknown = try #require(URL(string: "busu://plus?page=somewhere"))
        #expect(PlusHeroSlide(page: PlusLink.page(in: unknown)) == .station)
    }

    @Test func lockedLiveActivitiesOpenTheirOwnPage() {
        #expect(PlusLink.page(in: LockedActivity.url(.lockScreen)) == .lockScreen)
        #expect(PlusLink.page(in: LockedActivity.url(.stationWatch)) == .stationWatch)
        #expect(PlusLink.trigger(in: LockedActivity.url(.stationWatch)) == .liveActivity)
    }
}
