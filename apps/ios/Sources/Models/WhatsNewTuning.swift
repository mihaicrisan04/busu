import Foundation
import Observation

/// The What's New sheet's look and timing. Release builds always ship these
/// defaults; Debug builds tune them live from Settings → Developer → What's New
/// or the slider button on the sheet itself, and pick the winners back into
/// the defaults here.
struct WhatsNewTuning: Codable, Equatable {
    var stamp = WhatsNewStamp.bus
    var tone = StampTone.purple
    var heroSize: Double = 150
    var versionStyle = VersionStyle.auto
    var icons = IconStyle.symbols
    var iconSize: Double = 30
    var reveal = true
    /// Delay between rows as they reveal, in seconds.
    var stagger: Double = 0.06
    /// Three rows fit without scrolling on a phone; a fourth makes the sheet scroll.
    var itemCap = 3
    /// How long the map stays settled before the sheet comes up, in seconds.
    var showDelay: Double = 0.8
    var demo = WhatsNewDemo.off

    /// What the stamp says about the version.
    enum VersionStyle: String, CaseIterable, Codable {
        /// "2" for a major release, "1.2" otherwise.
        case auto
        case majorMinor
        case none

        func label(for version: String) -> String? {
            guard let version = SemanticVersion(version) else { return nil }
            switch self {
            case .auto: return version.short
            case .majorMinor: return "\(version.major).\(version.minor)"
            case .none: return nil
            }
        }
    }

    enum IconStyle: String, CaseIterable, Codable {
        /// SF Symbols, stamped.
        case symbols
        /// The signage illustrations where an item has one, symbols otherwise.
        case art
    }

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
