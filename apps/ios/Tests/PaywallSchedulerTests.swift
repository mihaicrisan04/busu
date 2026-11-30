@testable import Busu
import Foundation
import Testing

struct PaywallSchedulerTests {
    private let giftEndsAt = Date(timeIntervalSince1970: 1_800_000_000)
    private let day: TimeInterval = 86400
    private var scheduler: PaywallScheduler {
        PaywallScheduler(giftEndsAt: giftEndsAt)
    }

    private var paid: PlusAccess {
        .subscribed(plan: .yearly, until: nil, renews: true, inGrace: false)
    }

    /// Opens the app at `now` and shows whatever the scheduler asks for.
    @discardableResult
    private func open(
        _ history: inout PaywallHistory,
        at now: Date,
        access: PlusAccess? = nil,
        source: LaunchSource = .normal,
        onboarded: Bool = true,
        onboardedNow: Bool = false
    ) -> PaywallTrigger? {
        scheduler.recordOpen(&history, now: now)
        if onboardedNow {
            scheduler.recordOnboarded(&history, now: now)
        }
        let access = access ?? PlusAccess(entitlement: nil, now: now, giftEndsAt: giftEndsAt)
        let trigger = scheduler.next(history, access: access, source: source, onboarded: onboarded, now: now)
        if let trigger {
            scheduler.recordShown(trigger, &history, now: now)
        }
        return trigger
    }

    @Test func theLaunchSheetShowsOnceAfterOnboarding() {
        var history = PaywallHistory()
        let start = giftEndsAt + 20 * day
        #expect(open(&history, at: start, onboarded: false) == nil)
        #expect(open(&history, at: start, onboardedNow: true) == nil)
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
        #expect(open(&history, at: giftEndsAt - 40 * day) == nil)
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
        #expect(open(&history, at: giftEndsAt + 20 * day, onboardedNow: true) == nil)
        #expect(open(&history, at: giftEndsAt + 21 * day) == .launch)
        #expect(history.giftEndedShownAt == nil)
    }

    @Test func noLaunchSheetDuringTheGift() {
        var history = PaywallHistory()
        #expect(open(&history, at: giftEndsAt - 40 * day, onboardedNow: true) == nil)
        for daysLeft in stride(from: 39, through: 11, by: -1) {
            #expect(open(&history, at: giftEndsAt - Double(daysLeft) * day) == nil)
        }
        #expect(open(&history, at: giftEndsAt - 10 * day) == .giftEnding)
    }

    @Test func nothingOnTheOpenThatFinishedOnboarding() {
        var history = PaywallHistory()
        #expect(open(&history, at: giftEndsAt - 5 * day, onboardedNow: true) == nil)
        #expect(open(&history, at: giftEndsAt - 4 * day) == .giftEnding)
    }

    @Test func updatersFrom12WithNoOnboardedDateAreNotBlocked() {
        var installedAfter = PaywallHistory()
        #expect(open(&installedAfter, at: giftEndsAt + day) == .launch)

        var hereForTheGift = PaywallHistory(firstOpenAt: giftEndsAt - 40 * day, lastOpenAt: giftEndsAt - 40 * day)
        #expect(hereForTheGift.onboardedAt == nil)
        #expect(open(&hereForTheGift, at: giftEndsAt + day) == .giftEnded)
    }

    @Test func onboardingDuringTheGiftCountsAsBeingHereForIt() {
        var history = PaywallHistory(onboardedAt: giftEndsAt - 40 * day)
        #expect(history.firstOpenAt == nil)
        #expect(open(&history, at: giftEndsAt + day) == .giftEnded)
        #expect(open(&history, at: giftEndsAt + 2 * day) == nil)
    }

    /// A history with an onboarding date but no opens: the install still
    /// counts as here for the gift when its first open comes after the end.
    @Test func aGiftInstallWithNoRecordedOpensGetsTheGiftEndedSheet() throws {
        let suite = "PaywallSchedulerTests.giftInstall"
        let defaults = try #require(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        PaywallHistoryStore.update(defaults) { scheduler.recordOnboarded(&$0, now: giftEndsAt - 40 * day) }

        var history = PaywallHistoryStore.load(defaults)
        #expect(history.firstOpenAt == nil && history.lastOpenAt == nil)
        #expect(open(&history, at: giftEndsAt + 30 * day) == .giftEnded)
        #expect(history.giftEndedShownAt != nil && history.launchShownAt != nil)
        #expect(open(&history, at: giftEndsAt + 31 * day) == nil)
    }

    /// `BusuApp` records every launch from 1.3 on, so someone updating from
    /// 1.2 during the gift is known as a gift user once it ends.
    @Test func anUpdaterWhoLaunchedDuringTheGiftGetsTheGiftEndedSheet() throws {
        let suite = "PaywallSchedulerTests.updater"
        let defaults = try #require(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        PaywallHistoryStore.update(defaults) { scheduler.recordOpen(&$0, now: giftEndsAt - 40 * day) }

        var history = PaywallHistoryStore.load(defaults)
        #expect(history.firstOpenAt == giftEndsAt - 40 * day && history.onboardedAt == nil)
        #expect(open(&history, at: giftEndsAt + day) == .giftEnded)
    }

    @Test func historyWithoutTheNewFieldsDecodes() throws {
        let old = #"{"firstOpenAt":700000000,"launchShownAt":700000060,"shownAt":[700000060],"periodicShownAt":[],"opensSinceShown":3}"#
        let history = try JSONDecoder().decode(PaywallHistory.self, from: Data(old.utf8))
        #expect(history.opensSinceShown == 3)
        #expect(history.launchShownAt == Date(timeIntervalSinceReferenceDate: 700_000_060))
        #expect(history.lastOpenAt == nil)
        #expect(history.onboardedAt == nil)
    }

    @Test func periodicAfterFiveOpensAtMostEveryThirtyDaysAndFourTimesAYear() {
        var history = PaywallHistory()
        let after = giftEndsAt + 1
        #expect(open(&history, at: giftEndsAt - 40 * day) == nil)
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
        for opens in 2 ... 4 {
            #expect(open(&history, at: giftEndsAt + Double(100 + opens) * day) == nil)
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

    @Test func historyRoundTrips() throws {
        let defaults = try #require(UserDefaults(suiteName: "PaywallSchedulerTests"))
        defer { defaults.removePersistentDomain(forName: "PaywallSchedulerTests") }
        var history = PaywallHistory()
        open(&history, at: giftEndsAt - 40 * day, onboardedNow: true)
        open(&history, at: giftEndsAt + day)
        #expect(history.onboardedAt != nil && history.lastOpenAt != nil)
        PaywallHistoryStore.save(history, defaults)
        #expect(PaywallHistoryStore.load(defaults) == history)
    }
}
