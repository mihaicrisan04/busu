import SwiftUI

/// The stamps the default hero draws. A release can pin one through its
/// `highlights.hero` id; otherwise `WhatsNewTuning.stamp` picks.
enum WhatsNewStamp: String, CaseIterable, Codable {
    case bus
    case postage
    case seal
    case ticket

    /// The stamp a release names, or `fallback` when it names none this build knows.
    init(id: String?, fallback: WhatsNewStamp) {
        self = id.flatMap(Self.init(rawValue:)) ?? fallback
    }
}

/// The top of the What's New sheet: the hero registry. A big release that
/// wants its own hero adds its id to `WHATS_NEW_HEROES`, a case here and a
/// view under `Heroes/` (plus the Android twin); unknown ids fall back to the
/// tuned stamp, so a hero missing on one platform never breaks the sheet.
struct WhatsNewHero: View {
    let id: String?
    let version: String
    let tuning: WhatsNewTuning

    var body: some View {
        StampHero(
            stamp: WhatsNewStamp(id: id, fallback: tuning.stamp),
            label: tuning.versionStyle.label(for: version),
            size: tuning.heroSize,
            tone: tuning.tone
        )
    }
}
