import Foundation

/// The What's New feed bundled as `whats-new.json`, generated from every
/// `releases/x.y.z.yml` that has `highlights` (`bun scripts/whats-new.ts`, BUSU-25).
struct WhatsNewFeed: Decodable, Equatable {
    var releases: [Release]

    struct Release: Decodable, Equatable {
        let version: String
        let platforms: [String]
        /// A hero id from `WhatsNewHero`; nil or unknown draws the tuned stamp.
        let hero: String?
        let items: [Item]
    }

    struct Item: Decodable, Hashable {
        let icon: String
        let title: Localized
        let body: Localized
    }

    struct Localized: Decodable, Hashable {
        let ro: String
        let en: String

        /// In the language the app runs in.
        var text: String {
            Bundle.main.preferredLocalizations.first == "ro" ? ro : en
        }
    }

    static let bundled: WhatsNewFeed = {
        guard let url = Bundle.main.url(forResource: "whats-new", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let feed = try? JSONDecoder().decode(WhatsNewFeed.self, from: data)
        else { return WhatsNewFeed(releases: []) }
        return feed
    }()
}

/// What one presentation of the sheet shows: the items of one or more releases,
/// newest first, under the newest release's version and hero.
struct WhatsNewContent: Identifiable, Equatable {
    let version: String
    let hero: String?
    let items: [WhatsNewFeed.Item]

    var id: String {
        version
    }
}

/// When the sheet shows and what it holds. Pure, so the rules are unit-tested.
enum WhatsNewRules {
    static let platform = "ios"

    /// Every release this platform shipped after `lastSeen`, up to `current`,
    /// merged newest first and capped. Nil when there's nothing new to tell.
    static func unseen(in feed: WhatsNewFeed, lastSeen: SemanticVersion, current: SemanticVersion, cap: Int) -> WhatsNewContent? {
        merge(releases(in: feed, upTo: current).filter { $0.0 > lastSeen }, cap: cap)
    }

    /// The newest release up to `current`, for Settings → What's new.
    static func latest(in feed: WhatsNewFeed, current: SemanticVersion, cap: Int) -> WhatsNewContent? {
        merge(Array(releases(in: feed, upTo: current).prefix(1)), cap: cap)
    }

    private static func releases(in feed: WhatsNewFeed, upTo current: SemanticVersion) -> [(SemanticVersion, WhatsNewFeed.Release)] {
        feed.releases
            .filter { $0.platforms.contains(platform) && !$0.items.isEmpty }
            .compactMap { release in SemanticVersion(release.version).map { ($0, release) } }
            .filter { $0.0 <= current }
            .sorted { $0.0 > $1.0 }
    }

    private static func merge(_ releases: [(SemanticVersion, WhatsNewFeed.Release)], cap: Int) -> WhatsNewContent? {
        guard let newest = releases.first else { return nil }
        return WhatsNewContent(
            version: newest.1.version,
            hero: newest.1.hero,
            items: Array(releases.flatMap(\.1.items).prefix(max(cap, 1)))
        )
    }
}
