import Foundation
import Observation

/// The What's New sheet's timing. Release builds always ship these defaults;
/// Debug builds tune them live from Settings → Developer → What's New or the
/// slider button on the sheet itself, and pick the winners back into the
/// defaults here.
struct WhatsNewTuning: Codable, Equatable {
    var itemCap = 4
    /// How long the map stays settled before the sheet comes up, in seconds.
    var showDelay: Double = 0.8
    /// How long an item's tab takes to fill, once, in seconds.
    var fillDuration: Double = 8
    /// When the graphic's number rolls, in seconds into the fill.
    var beatAt: Double = 2.5
    var demo = WhatsNewDemo.off
    /// Debug: the copy for this reader instead of their Busu+ access.
    var variant: WhatsNewVariant?
    /// Debug: the item the sheet opens on, from 0.
    var startItem = 0

    @MainActor static var current: WhatsNewTuning {
        #if DEBUG
            DebugWhatsNewTuning.shared.value
        #else
            WhatsNewTuning()
        #endif
    }
}

/// Sample content for tuning on a device before a release has highlights.
enum WhatsNewDemo: String, CaseIterable, Codable {
    /// The real bundled feed.
    case off
    case one
    case three
    case four
    /// Long Romanian lines, to see wrapping.
    case long
    /// Two releases merged, as for someone who skipped one.
    case skipped
}

#if DEBUG

    /// The persisted knobs behind `WhatsNewTuning.current`.
    @MainActor @Observable
    final class DebugWhatsNewTuning {
        static let shared = DebugWhatsNewTuning()

        var value: WhatsNewTuning {
            didSet {
                // the beat plays inside the fill
                if value.beatAt >= value.fillDuration {
                    value.beatAt = max(value.fillDuration - 0.1, 0)
                }
                UserDefaults.standard.set(try? JSONEncoder().encode(value), forKey: Self.key)
            }
        }

        private static let key = "debug.whatsNewTuning"

        private init() {
            value = UserDefaults.standard.data(forKey: Self.key)
                .flatMap { try? JSONDecoder().decode(WhatsNewTuning.self, from: $0) } ?? WhatsNewTuning()
        }

        func reset() {
            value = WhatsNewTuning()
        }
    }

#endif
