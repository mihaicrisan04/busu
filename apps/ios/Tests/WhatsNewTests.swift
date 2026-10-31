import Foundation
import Testing
@testable import Busu

struct WhatsNewTests {
    private func item(_ name: String) -> WhatsNewFeed.Item {
        WhatsNewFeed.Item(icon: "new", title: .init(ro: name, en: name), body: .init(ro: name, en: name))
    }

    private func release(_ version: String, _ items: [String], hero: String? = nil, platforms: [String] = ["ios", "android"]) -> WhatsNewFeed.Release {
        WhatsNewFeed.Release(version: version, platforms: platforms, hero: hero, items: items.map(item))
    }

    private func unseen(_ feed: [WhatsNewFeed.Release], lastSeen: String, current: String, cap: Int = 4) -> WhatsNewContent? {
        WhatsNewRules.unseen(
            in: WhatsNewFeed(releases: feed),
            lastSeen: SemanticVersion(lastSeen)!,
            current: SemanticVersion(current)!,
            cap: cap
        )
    }

    @Test func versionLabels() {
        #expect(WhatsNewTuning.VersionStyle.auto.label(for: "1.2.0") == "1.2")
        #expect(WhatsNewTuning.VersionStyle.auto.label(for: "2.0.0") == "2")
        #expect(WhatsNewTuning.VersionStyle.majorMinor.label(for: "2.0.0") == "2.0")
        #expect(WhatsNewTuning.VersionStyle.none.label(for: "1.2.0") == nil)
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
        let feed = [release("1.2.0", ["old"], hero: "seal"), release("1.3.0", ["new1", "new2"])]
        let content = unseen(feed, lastSeen: "1.1.0", current: "1.3.0")
        #expect(content?.version == "1.3.0")
        #expect(content?.items.map(\.title.en) == ["new1", "new2", "old"])
        #expect(content?.hero == nil)
    }

    @Test func unknownHeroFallsBackToTheTunedStamp() {
        #expect(WhatsNewStamp(id: "seal", fallback: .bus) == .seal)
        #expect(WhatsNewStamp(id: "fireworks-v3", fallback: .bus) == .bus)
        #expect(WhatsNewStamp(id: nil, fallback: .ticket) == .ticket)
    }

    @Test func capsTheItems() {
        let feed = [release("1.3.0", ["a", "b", "c"]), release("1.2.0", ["d", "e"])]
        #expect(unseen(feed, lastSeen: "1.0.0", current: "1.3.0", cap: 4)?.items.count == 4)
    }

    @Test func ignoresFutureReleasesAndOtherPlatforms() {
        let feed = [release("1.4.0", ["future"]), release("1.3.0", ["android"], platforms: ["android"]), release("1.2.0", ["ios"])]
        #expect(unseen(feed, lastSeen: "1.0.0", current: "1.3.0")?.items.map(\.title.en) == ["ios"])
    }

    @Test func latestIsTheNewestShippedRelease() {
        let feed = WhatsNewFeed(releases: [release("1.2.0", ["old"]), release("1.3.0", ["new"])])
        #expect(WhatsNewRules.latest(in: feed, current: SemanticVersion("1.3.1")!, cap: 4)?.items.map(\.title.en) == ["new"])
    }

    @Test func bundledFeedDecodes() throws {
        let json = #"{"releases":[{"version":"1.2.0","platforms":["ios"],"hero":null,"items":[{"icon":"locate","title":{"ro":"a","en":"b"},"body":{"ro":"c","en":"d"}}]}]}"#
        let feed = try JSONDecoder().decode(WhatsNewFeed.self, from: Data(json.utf8))
        #expect(feed.releases.first?.items.first?.title.en == "b")
    }
}
