import Foundation
import Testing
@testable import Busu

struct PaywallSchedulerTests {
    private let giftEndsAt = Date(timeIntervalSince1970: 1_800_000_000)
    private let day: TimeInterval = 86400
    private var scheduler: PaywallScheduler { PaywallScheduler(giftEndsAt: giftEndsAt) }
    private var paid: PlusAccess { .subscribed(plan: .yearly, until: nil, renews: true, inGrace: false) }

    /// Opens the app at `now` and shows whatever the scheduler asks for.
    @discardableResult
    private func open(
        _ history: inout PaywallHistory,
        at now: Date,
        access: PlusAccess? = nil,
        source: LaunchSource = .normal,
        onboarded: Bool = true
    ) -> PaywallTrigger? {
        scheduler.recordOpen(&history, now: now)
        let access = access ?? PlusAccess(entitlement: nil, now: now, giftEndsAt: giftEndsAt)
        let trigger = scheduler.next(history, access: access, source: source, onboarded: onboarded, now: now)
        if let trigger {
            scheduler.recordShown(trigger, &history, now: now)
        }
        return trigger
    }

    @Test func theLaunchSheetShowsOnceAfterOnboarding() {
        var history = PaywallHistory()
        let start = giftEndsAt - 40 * day
        #expect(open(&history, at: start, onboarded: false) == nil)
        #expect(open(&history, at: start + 60) == .launch)
        for hour in 1 ... 20 {
            #expect(open(&history, at: start + Double(hour) * 3600) == nil)
        }
    }

    @Test func whatsNewCountsAsTheLaunchSheet() {
        var history = PaywallHistory()
        scheduler.recordShown(.whatsNew, &history, now: giftEndsAt - 40 * day)
        #expect(open(&history, at: giftEndsAt - 39 * day) == nil)
    }

    @Test func theGiftSheetsShowTenDaysBeforeAndOnTheFirstOpenAfter() {
        var history = PaywallHistory()
        open(&history, at: giftEndsAt - 40 * day)
        #expect(open(&history, at: giftEndsAt - 11 * day) == nil)
        #expect(open(&history, at: giftEndsAt - 10 * day) == .giftEnding)
        #expect(open(&history, at: giftEndsAt - 2 * day) == nil)
        #expect(open(&history, at: giftEndsAt + 3 * day) == .giftEnded)
        #expect(open(&history, at: giftEndsAt + 4 * day) == nil)
    }

    @Test func aGiftSheetStandsInForTheLaunchSheet() {
        var history = PaywallHistory()
        #expect(open(&history, at: giftEndsAt - 5 * day) == .giftEnding)
        #expect(history.launchShownAt != nil)
        #expect(open(&history, at: giftEndsAt - 4 * day) == nil)
    }

    @Test func installsAfterTheGiftNeverHearOfIt() {
        var history = PaywallHistory()
        #expect(open(&history, at: giftEndsAt + 20 * day) == .launch)
        #expect(history.giftEndedShownAt == nil)
    }

    @Test func periodicAfterFiveOpensAtMostEveryThirtyDaysAndFourTimesAYear() {
        var history = PaywallHistory()
        let after = giftEndsAt + 1
        open(&history, at: giftEndsAt - 40 * day)
        #expect(open(&history, at: after) == .giftEnded)

        var shown: [Date] = []
        var now = after
        for _ in 0 ..< 365 * 2 where now < after + 365 * day {
            now += day / 2
            if open(&history, at: now) == .periodic {
                shown.append(now)
            }
        }
        #expect(shown.count == 4)
        let gaps = zip(shown.dropFirst(), shown).map { $0.timeIntervalSince($1) }
        #expect(gaps.allSatisfy { $0 >= 30 * day })
        #expect(shown[0].timeIntervalSince(after) >= 30 * day)
    }

    @Test func periodicWaitsForFiveOpens() {
        var history = PaywallHistory()
        open(&history, at: giftEndsAt + day)
        #expect(open(&history, at: giftEndsAt + 100 * day) == nil)
        for n in 2 ... 4 {
            #expect(open(&history, at: giftEndsAt + Double(100 + n) * day) == nil)
        }
        #expect(open(&history, at: giftEndsAt + 105 * day) == .periodic)
    }

    @Test func neverFromAWidgetNotificationOrDeepLink() {
        for source in [LaunchSource.widget, .notification, .deepLink] {
            var history = PaywallHistory()
            #expect(open(&history, at: giftEndsAt - 40 * day, source: source) == nil)
            #expect(open(&history, at: giftEndsAt + day, source: source) == nil)
        }
    }

    @Test func neverForSomeoneWhoBoughtIt() {
        var history = PaywallHistory()
        #expect(open(&history, at: giftEndsAt - 40 * day, access: paid) == nil)
        #expect(open(&history, at: giftEndsAt - 5 * day, access: .lifetime) == nil)
        #expect(open(&history, at: giftEndsAt + day, access: paid) == nil)
    }

    @Test func historyRoundTrips() {
        let defaults = UserDefaults(suiteName: "PaywallSchedulerTests")!
        defer { defaults.removePersistentDomain(forName: "PaywallSchedulerTests") }
        var history = PaywallHistory()
        open(&history, at: giftEndsAt - 40 * day)
        PaywallHistoryStore.save(history, defaults)
        #expect(PaywallHistoryStore.load(defaults) == history)
    }
}
