import Foundation

/// The What's New feed bundled as `whats-new.json`, generated from every
/// `releases/x.y.z.yml` that has `highlights` (`bun scripts/whats-new.ts`, BUSU-25).
struct WhatsNewFeed: Decodable, Equatable {
    var releases: [Release]

    struct Release: Decodable, Equatable {
        let version: String
        let platforms: [String]
        let items: [Item]
    }

    /// One page of the sheet. Ids stay strings so a feed naming one this build
    /// doesn't know still decodes; `resolved(for:)` drops what it can't draw.
    struct Item: Decodable, Hashable {
        let icon: String
        let title: Localized
        let body: Localized
        var graphic: String?
        var tab: Localized?
        var chip: String?
        var action: String?
        var afterGift: AfterGift?
    }

    /// An item's copy once the gift is over, and its action for someone who bought nothing.
    struct AfterGift: Decodable, Hashable {
        let title: Localized
        let body: Localized
        var action: String?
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

/// The chip over an item's text while the gift runs. Every id in `WHATS_NEW_CHIPS`.
enum WhatsNewChip: String {
    /// "Free until 8 March"
    case gift
    /// "In Busu+, free until 8 March"
    case inPlus
}

/// An item's secondary button. Every id in `WHATS_NEW_ACTIONS`.
enum WhatsNewAction: String {
    case addWidget
    case findStation
    case paywall

    /// The analytics name.
    var event: String {
        switch self {
        case .addWidget: "add_widget"
        case .findStation: "find_station"
        case .paywall: "paywall"
        }
    }
}

/// Who's reading, as far as the sheet's copy goes. Resolved when it appears.
enum WhatsNewVariant: String, CaseIterable, Codable {
    /// Busu+ is on as the launch gift.
    case gift
    /// The gift is over and nothing was bought.
    case afterGift
    /// A subscription or Lifetime.
    case bought

    init(access: PlusAccess, now: Date = .now) {
        switch access {
        case let .gift(until): self = now < until ? .gift : .afterGift
        case .free: self = .afterGift
        case .lifetime, .subscribed: self = .bought
        }
    }

    /// The analytics name.
    var event: String {
        switch self {
        case .gift: "gift"
        case .afterGift: "after_gift"
        case .bought: "bought"
        }
    }
}

/// One page as this reader sees it.
struct WhatsNewPage: Hashable {
    let icon: String
    let graphic: WhatsNewGraphicKind?
    let tab: String
    let title: String
    let body: String
    let chip: WhatsNewChip?
    let action: WhatsNewAction?

    /// The title as the description's bold lead: "Busu+ is already on."
    var lead: String {
        guard let last = title.last, !".?!".contains(last) else { return title }
        return title + "."
    }
}

extension WhatsNewFeed.Item {
    /// The page for `variant`. The gift's chip and copy only show during it;
    /// after it, the `afterGift` copy, and its action for someone who bought
    /// nothing. `canSell` false (no store in this build) swaps "See plans"
    /// for "Add a widget".
    func resolved(for variant: WhatsNewVariant, canSell: Bool = true) -> WhatsNewPage {
        let late = variant == .gift ? nil : afterGift
        var action = (variant == .afterGift ? late?.action ?? action : action).flatMap(WhatsNewAction.init(rawValue:))
        if action == .paywall, !canSell {
            action = .addWidget
        }
        let title = (late?.title ?? title).text
        return WhatsNewPage(
            icon: icon,
            graphic: graphic.flatMap(WhatsNewGraphicKind.init(rawValue:)),
            tab: tab?.text ?? title,
            title: title,
            body: (late?.body ?? body).text,
            chip: variant == .gift ? chip.flatMap(WhatsNewChip.init(rawValue:)) : nil,
            action: action
        )
    }
}

/// What one presentation of the sheet shows: the items of one or more releases,
/// newest first, under the newest release's version.
struct WhatsNewContent: Identifiable, Equatable {
    let version: String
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
            items: Array(releases.flatMap(\.1.items).prefix(max(cap, 1)))
        )
    }
}
