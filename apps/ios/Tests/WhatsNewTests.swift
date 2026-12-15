@testable import Busu
import Foundation
import SwiftUI
import Testing
import UIKit

struct WhatsNewTests {
    private func item(_ name: String) -> WhatsNewFeed.Item {
        WhatsNewFeed.Item(icon: "new", title: .init(ro: name, en: name), body: .init(ro: name, en: name))
    }

    private func release(_ version: String, _ items: [String], platforms: [String] = ["ios", "android"]) -> WhatsNewFeed.Release {
        WhatsNewFeed.Release(version: version, platforms: platforms, items: items.map(item))
    }

    private func localized(_ text: String) -> WhatsNewFeed.Localized {
        .init(ro: text, en: text)
    }

    /// 1.3's Busu+ item, shaped like the yml.
    private var plusItem: WhatsNewFeed.Item {
        WhatsNewFeed.Item(
            icon: "widget", title: localized("Busu+ is already on"), body: localized("A gift."),
            graphic: "homeScreen", tab: localized("Busu+"), chip: "gift", action: "addWidget",
            afterGift: .init(title: localized("Busu+ is here"), body: localized("Widgets."), action: "paywall")
        )
    }

    private func unseen(_ feed: [WhatsNewFeed.Release], lastSeen: String, current: String, cap: Int = 4) -> WhatsNewContent? {
        WhatsNewRules.unseen(
            in: WhatsNewFeed(releases: feed),
            lastSeen: SemanticVersion(lastSeen)!,
            current: SemanticVersion(current)!,
            cap: cap
        )
    }

    @Test func showsTheUpdateOnce() {
        let feed = [release("1.2.0", ["a", "b"])]
        #expect(unseen(feed, lastSeen: "1.1.0", current: "1.2.0")?.items.count == 2)
        #expect(unseen(feed, lastSeen: "1.2.0", current: "1.2.0") == nil)
    }

    @Test func freshInstallSeesNothing() {
        #expect(unseen([release("1.2.0", ["a"])], lastSeen: "1.2.0", current: "1.2.0") == nil)
    }

    @Test func patchReleaseWithoutHighlightsShowsNothingNew() {
        #expect(unseen([release("1.2.0", ["a"])], lastSeen: "1.2.0", current: "1.2.1") == nil)
    }

    @Test func skippedVersionsMergeNewestFirstUnderTheNewestRelease() {
        let feed = [release("1.2.0", ["old"]), release("1.3.0", ["new1", "new2"])]
        let content = unseen(feed, lastSeen: "1.1.0", current: "1.3.0")
        #expect(content?.version == "1.3.0")
        #expect(content?.items.map(\.title.en) == ["new1", "new2", "old"])
    }

    @Test func capsTheItems() {
        let feed = [release("1.3.0", ["a", "b", "c"]), release("1.2.0", ["d", "e"])]
        #expect(unseen(feed, lastSeen: "1.0.0", current: "1.3.0", cap: 4)?.items.count == 4)
    }

    @Test func ignoresFutureReleasesAndOtherPlatforms() {
        let feed = [release("1.4.0", ["future"]), release("1.3.0", ["android"], platforms: ["android"]), release("1.2.0", ["ios"])]
        #expect(unseen(feed, lastSeen: "1.0.0", current: "1.3.0")?.items.map(\.title.en) == ["ios"])
    }

    @Test func latestIsTheNewestShippedRelease() throws {
        let feed = WhatsNewFeed(releases: [release("1.2.0", ["old"]), release("1.3.0", ["new"])])
        #expect(try WhatsNewRules.latest(in: feed, current: #require(SemanticVersion("1.3.1")), cap: 4)?.items.map(\.title.en) == ["new"])
    }

    @Test func bundledFeedDecodes() throws {
        let json = #"{"releases":[{"version":"1.2.0","platforms":["ios"],"items":[{"icon":"locate","title":{"ro":"a","en":"b"},"body":{"ro":"c","en":"d"}}]}]}"#
        let feed = try JSONDecoder().decode(WhatsNewFeed.self, from: Data(json.utf8))
        #expect(feed.releases.first?.items.first?.title.en == "b")
        #expect(feed.releases.first?.items.first?.graphic == nil)
    }

    @Test func newFieldsDecodeAndAndroidOnlyOnesAreIgnored() throws {
        let json = #"""
        {"icon":"widget","graphic":"homeScreen","tab":{"ro":"Busu+","en":"Busu+"},"chip":"gift","action":"addWidget",
         "title":{"ro":"a","en":"b"},"body":{"ro":"c","en":"d"},
         "android":{"title":{"ro":"x","en":"y"},"body":{"ro":"x","en":"y"}},
         "afterGift":{"title":{"ro":"e","en":"f"},"body":{"ro":"g","en":"h"},"action":"paywall"}}
        """#
        let item = try JSONDecoder().decode(WhatsNewFeed.Item.self, from: Data(json.utf8))
        #expect(item.graphic == "homeScreen")
        #expect(item.afterGift?.action == "paywall")
    }

    @Test func theBundled13ReleaseHasFourItemsInOrderWithKnownIds() throws {
        let url = try #require(Bundle.main.url(forResource: "whats-new", withExtension: "json"))
        let feed = try JSONDecoder().decode(WhatsNewFeed.self, from: Data(contentsOf: url))
        let release = try #require(feed.releases.first { $0.version == "1.3.0" })
        let pages = release.items.map { $0.resolved(for: .gift) }
        #expect(pages.map(\.graphic) == [.homeScreen, .lockScreen, .station, .timetable])
        #expect(pages.map(\.chip) == [.gift, .inPlus, nil, nil])
        #expect(pages.map(\.action) == [.addWidget, nil, .findStation, nil])
    }

    private func bundled13() throws -> WhatsNewFeed.Release {
        let url = try #require(Bundle.main.url(forResource: "whats-new", withExtension: "json"))
        let feed = try JSONDecoder().decode(WhatsNewFeed.self, from: Data(contentsOf: url))
        return try #require(feed.releases.first { $0.version == "1.3.0" })
    }

    /// After the gift the Lock Screen is locked for anyone who didn't buy.
    @Test func afterTheGiftTheLockScreenItemSaysItsBusuPlus() throws {
        let lockScreen = try #require(bundled13().items.first { $0.graphic == "lockScreen" })
        let late = try #require(lockScreen.afterGift)
        #expect(late.body.en.contains("Busu+"))
        #expect(late.body.ro.contains("Busu+"))
        #expect(lockScreen.resolved(for: .afterGift).chip == nil)
    }

    @Test func the13CopyUsesTypographicApostrophes() throws {
        let copy = try bundled13().items.flatMap { item in
            [item.title, item.body, item.tab, item.afterGift?.title, item.afterGift?.body].compactMap { $0?.en }
        }
        #expect(!copy.isEmpty)
        #expect(copy.filter { $0.contains("'") }.isEmpty)
    }

    @Test func variantFollowsAccess() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        #expect(WhatsNewVariant(access: .gift(until: now.addingTimeInterval(60)), now: now) == .gift)
        #expect(WhatsNewVariant(access: .gift(until: now), now: now) == .afterGift)
        #expect(WhatsNewVariant(access: .free, now: now) == .afterGift)
        #expect(WhatsNewVariant(access: .lifetime, now: now) == .bought)
        #expect(WhatsNewVariant(
            access: .subscribed(plan: .yearly, until: nil, renews: true, inGrace: false), now: now
        ) == .bought)
    }

    @Test func giftReadersGetTheGiftCopyChipAndAction() {
        let page = plusItem.resolved(for: .gift)
        #expect(page.title == "Busu+ is already on")
        #expect(page.lead == "Busu+ is already on.")
        #expect(page.chip == .gift)
        #expect(page.action == .addWidget)
        #expect(page.graphic == .homeScreen)
        #expect(page.tab == "Busu+")
    }

    @Test func afterTheGiftItSellsWithoutAChip() {
        let page = plusItem.resolved(for: .afterGift)
        #expect(page.title == "Busu+ is here")
        #expect(page.body == "Widgets.")
        #expect(page.chip == nil)
        #expect(page.action == .paywall)
    }

    @Test func buyersGetTheAfterGiftCopyButNoPitch() {
        let page = plusItem.resolved(for: .bought)
        #expect(page.title == "Busu+ is here")
        #expect(page.chip == nil)
        #expect(page.action == .addWidget)
    }

    @Test func seePlansFallsBackToAddAWidgetWithoutAStore() {
        #expect(plusItem.resolved(for: .afterGift, canSell: false).action == .addWidget)
    }

    @Test func olderItemsUseTheirTitleAsTabAndHaveNoGraphic() {
        let page = item("Green every Friday").resolved(for: .gift)
        #expect(page.tab == "Green every Friday")
        #expect(page.graphic == nil)
        #expect(page.chip == nil)
        #expect(page.action == nil)
    }

    @Test func unknownIdsAreDropped() {
        var future = plusItem
        future.graphic = "hologram"
        future.chip = "confetti"
        future.action = "teleport"
        let page = future.resolved(for: .gift)
        #expect(page.graphic == nil)
        #expect(page.chip == nil)
        #expect(page.action == nil)
    }

    @Test func leadKeepsTitlesThatAlreadyEndInPunctuation() {
        #expect(item("Ready?").resolved(for: .gift).lead == "Ready?")
        #expect(item("Ready").resolved(for: .gift).lead == "Ready.")
    }

    @Test func fillPlaysOnceAndPauses() {
        let start = Date(timeIntervalSince1970: 0)
        var fill = WhatsNewFill(since: start)
        #expect(fill.progress(at: start.addingTimeInterval(1.5), duration: 3) == 0.5)
        fill = WhatsNewFill(elapsed: fill.seconds(at: start.addingTimeInterval(1)))
        #expect(fill.progress(at: start.addingTimeInterval(100), duration: 3) == 1.0 / 3)
        #expect(WhatsNewFill(since: start).progress(at: start.addingTimeInterval(10), duration: 3) == 1)
    }
}

/// What VoiceOver can reach in the sheet, read off the hosted view's
/// accessibility tree the way the system builds it.
@MainActor
struct WhatsNewAccessibilityTests {
    @Test func graphicsAreNeverInTheAccessibilityTree() async throws {
        let content = try #require(WhatsNewStore.shared.latest)
        let firstTitle: ([String]) -> Bool = { labels in
            labels.contains { $0.contains("list of stops") || $0.contains("lista de stații") }
        }
        let labels = try await AccessibilityTree.labels(of: WhatsNewSheet(content: content), isReady: firstTitle)
        #expect(firstTitle(labels), "\(labels)")
        // line 25's stops (item 1) and the stop on the map (item 3)
        #expect(labels.filter { $0.contains("Mănăștur") || $0.contains("Memorandumului") }.isEmpty, "\(labels)")
        // only the current item's text speaks, not item 2's
        #expect(labels.filter { $0.contains("pick Traffic") || $0.contains("alege Trafic") }.isEmpty, "\(labels)")
    }

    @Test func theMapTypeGraphicsControlsStaySilent() async throws {
        let latest = try #require(WhatsNewStore.shared.latest)
        let content = WhatsNewContent(version: latest.version, items: latest.items.filter { $0.graphic == "mapType" })
        try #require(content.items.count == 1)
        let bodyText: ([String]) -> Bool = { labels in
            labels.contains { $0.contains("pick Traffic") || $0.contains("alege Trafic") }
        }
        let labels = try await AccessibilityTree.labels(of: WhatsNewSheet(content: content), isReady: bodyText)
        #expect(bodyText(labels), "\(labels)")
        // the capsule's buttons and the picker's title and options
        let controls = ["Show my location", "Arată locația mea", "Map type", "Tipul hărții", "Simple", "Simplă"]
        #expect(labels.filter { label in controls.contains { label.contains($0) } }.isEmpty, "\(labels)")
    }
}

@MainActor
enum AccessibilityTree {
    /// Every element's label, in order, as hosted in a phone-sized window,
    /// once `isReady` holds or 10 seconds have passed: a slow runner builds the tree late.
    static func labels(of view: some View, isReady: ([String]) -> Bool) async throws -> [String] {
        enableAccessibility()
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.frame = CGRect(x: 0, y: 0, width: 402, height: 874)
        window.rootViewController = UIHostingController(rootView: view)
        window.makeKeyAndVisible()
        defer { window.isHidden = true }
        let deadline = ContinuousClock.now + .seconds(10)
        while true {
            try await Task.sleep(for: .milliseconds(200))
            var labels: [String] = []
            walk(window, into: &labels)
            if isReady(labels) || ContinuousClock.now >= deadline {
                return labels
            }
        }
    }

    /// SwiftUI builds its accessibility tree only while an assistive
    /// technology asks for it; this is the switch XCTest's automation flips.
    private static func enableAccessibility() {
        guard let handle = dlopen("/usr/lib/libAccessibility.dylib", RTLD_NOW),
              let symbol = dlsym(handle, "_AXSApplicationAccessibilitySetEnabled")
        else { return }
        typealias SetEnabled = @convention(c) (Bool) -> Void
        unsafeBitCast(symbol, to: SetEnabled.self)(true)
    }

    private static func walk(_ node: NSObject, into labels: inout [String]) {
        if node.accessibilityElementsHidden {
            return
        }
        if let view = node as? UIView, view.isHidden || view.alpha == 0 {
            return
        }
        if node.isAccessibilityElement {
            labels.append(node.accessibilityLabel ?? "")
            return
        }
        if let elements = node.accessibilityElements as? [NSObject] {
            elements.forEach { walk($0, into: &labels) }
            return
        }
        let count = node.accessibilityElementCount()
        if count > 0, count != NSNotFound {
            for index in 0 ..< count {
                if let element = node.accessibilityElement(at: index) as? NSObject {
                    walk(element, into: &labels)
                }
            }
            return
        }
        (node as? UIView)?.subviews.forEach { walk($0, into: &labels) }
    }
}
