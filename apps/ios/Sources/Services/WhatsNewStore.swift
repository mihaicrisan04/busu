import Foundation
import Observation

/// Shows the What's New sheet once after an update (BUSU-25). A fresh install
/// starts with this version marked seen; an update shows every release since
/// the last one seen, merged, once the map has settled. The version is marked
/// seen when the sheet comes up, so a kill mid-sheet doesn't bring it back.
@MainActor @Observable
final class WhatsNewStore {
    static let shared = WhatsNewStore()
    static let lastSeenKey = "whatsNew.lastSeenVersion"

    /// Drives the map's sheet.
    var presented: WhatsNewContent?

    var lastSeen: String? {
        didSet { UserDefaults.standard.set(lastSeen, forKey: Self.lastSeenKey) }
    }

    /// Set when a notification tap opened the app: that launch is about the
    /// notification, so the sheet waits for the next one.
    var isDeferredThisLaunch = false

    /// What the map last showed, for the dismissal event (the sheet's item is nil by then).
    private var shown: WhatsNewContent?

    private init() {
        lastSeen = UserDefaults.standard.string(forKey: Self.lastSeenKey)
    }

    /// Run at launch, before onboarding can finish: someone onboarded before
    /// this feature existed has seen nothing yet, a fresh install has nothing to catch up on.
    func bootstrap(onboarded: Bool) {
        guard lastSeen == nil else { return }
        lastSeen = onboarded ? "0" : SemanticVersion.current.description
    }

    /// What the next launch on the map would show.
    var pending: WhatsNewContent? {
        let seen = lastSeen.flatMap(SemanticVersion.init) ?? SemanticVersion.current
        return WhatsNewRules.unseen(in: feed, lastSeen: seen, current: SemanticVersion.current, cap: tuning.itemCap)
    }

    /// The newest release's highlights, for Settings → What's new.
    var latest: WhatsNewContent? {
        WhatsNewRules.latest(in: feed, current: SemanticVersion.current, cap: tuning.itemCap)
    }

    func markSeen() {
        lastSeen = SemanticVersion.current.description
    }

    /// The map is settled with nothing on top of it: show what's pending.
    func presentPending() {
        guard presented == nil, !isDeferredThisLaunch, let content = pending else { return }
        Telemetry.track(.whatsNewShown(from: lastSeen ?? "", to: content.version, hero: content.hero ?? "default"))
        markSeen()
        shown = content
        presented = content
    }

    func didDismiss() {
        guard let shown else { return }
        Telemetry.track(.whatsNewDismissed(version: shown.version))
        self.shown = nil
    }

    private var tuning: WhatsNewTuning {
        WhatsNewTuning.current
    }

    private var feed: WhatsNewFeed {
        #if DEBUG
            WhatsNewFeed.demo(tuning.demo) ?? .bundled
        #else
            .bundled
        #endif
    }
}

#if DEBUG

    extension SemanticVersion {
        /// The minor release before this one, for demos and simulated updates.
        var previousMinor: String {
            "\(major).\(max(minor - 1, 0)).0"
        }
    }

    extension WhatsNewFeed {
        /// Sample releases dated relative to this build, from the 1.1 notes, so
        /// the rules treat them as real.
        static func demo(_ demo: WhatsNewDemo) -> WhatsNewFeed? {
            let current = SemanticVersion.current
            let previous = current.previousMinor
            let release = { (version: String, items: [Item]) in
                Release(version: version, platforms: ["ios", "android"], hero: nil, items: items)
            }
            switch demo {
            case .off: return nil
            case .one: return WhatsNewFeed(releases: [release(current.description, [sampleItems[0]])])
            case .three: return WhatsNewFeed(releases: [release(current.description, Array(sampleItems.prefix(3)))])
            case .four: return WhatsNewFeed(releases: [release(current.description, Array(sampleItems.prefix(4)))])
            case .long: return WhatsNewFeed(releases: [release(current.description, longItems)])
            case .skipped:
                return WhatsNewFeed(releases: [
                    release(current.description, Array(sampleItems.prefix(2))),
                    release(previous, Array(sampleItems.suffix(2)))
                ])
            }
        }

        private static func item(_ icon: String, _ title: (String, String), _ body: (String, String)) -> Item {
            Item(icon: icon, title: Localized(ro: title.0, en: title.1), body: Localized(ro: body.0, en: body.1))
        }

        private static let sampleItems = [
            item(
                "locate",
                ("Harta te duce pe strada ta", "The map takes you to your street"),
                ("Apeși localizarea și vezi autobuzele din jur, unul câte unul.", "Tap locate and see the buses around you, one by one.")
            ),
            item(
                "stop",
                ("Stații mai mari", "Bigger stops"),
                ("Mai ușor de atins pe hartă, cu degetul mare.", "Easier to tap on the map, even with your thumb.")
            ),
            item(
                "favorite",
                ("Favoritele, lângă orar", "Favourites next to the timetable"),
                ("Steaua stă acum chiar lângă titlul orarului.", "The star now sits right next to the timetable title.")
            ),
            item(
                "night",
                ("Ecrane clare noaptea", "Clear screens at night"),
                ("Îți spun când pleacă primul autobuz dimineața.", "Busu tells you when the first bus leaves in the morning.")
            )
        ]

        private static let longItems = [
            item(
                "language",
                ("Poți alege limba aplicației direct din Setări", "Pick the app language right from Settings"),
                (
                    "Româna sau engleza, fără să mai cauți prin setările telefonului, iar orarele și notificările te urmează imediat.",
                    "Romanian or English, without digging through your phone’s settings, and timetables and notifications follow right away."
                )
            ),
            item(
                "timetable",
                ("Orarele stau aliniate, chiar și la orele aglomerate", "Timetables line up, even at the busiest hours"),
                (
                    "Când o linie nu circulă într-o zi, îți spun în ce zile circulă, ca să nu mai ghicești.",
                    "When a line doesn’t run on a given day, Busu tells you which days it does, so you don’t have to guess."
                )
            ),
            sampleItems[2]
        ]
    }

#endif
