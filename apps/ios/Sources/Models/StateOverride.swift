import Foundation
import Observation

/// A loading, empty, night or offline state pinned in place so it can be
/// reviewed on a device. Only Debug builds can set one (Settings → Developer);
/// Release always reads the empty override and runs on real data.
struct StateOverride: Equatable {
    /// Shown instead of the real live status. Nil follows the real one.
    var liveStatus: LiveStatus?
    /// Skeletons and the loading pill stay up after data arrives.
    var holdLoading = false
    /// Stations have no arrivals, favourites are hidden, lines have no timetable.
    var forceEmpty = false
    /// Which illustration family the empty states draw.
    var illustrations = IllustrationSet.signage

    var forcedStatus: LiveStatus? {
        liveStatus ?? (holdLoading ? .loading : nil)
    }

    /// Station arrivals stay skeletons.
    var holdsArrivals: Bool {
        forcedStatus == .loading
    }

    /// Station arrivals read as none.
    var hidesArrivals: Bool {
        forceEmpty || forcedStatus == .asleep || forcedStatus == .offline
    }

    /// No live bus on the map.
    var hidesVehicles: Bool {
        forcedStatus.map { $0 != .running } ?? false
    }

    /// The line lists act as if no line has synced: skeletons, or the offline state.
    var withholdsLines: Bool {
        holdLoading || liveStatus == .offline
    }

    @MainActor static var current: StateOverride {
        #if DEBUG
            DebugOverrides.shared.value
        #else
            StateOverride()
        #endif
    }
}

#if DEBUG

    /// The persisted switches behind `StateOverride.current`.
    @MainActor @Observable
    final class DebugOverrides {
        static let shared = DebugOverrides()

        var value: StateOverride {
            didSet { save() }
        }

        private let defaults = UserDefaults.standard

        private init() {
            value = StateOverride(
                liveStatus: defaults.string(forKey: Key.liveStatus).flatMap(LiveStatus.init(rawValue:)),
                holdLoading: defaults.bool(forKey: Key.holdLoading),
                forceEmpty: defaults.bool(forKey: Key.forceEmpty),
                illustrations: defaults.string(forKey: Key.illustrations).flatMap(IllustrationSet.init(rawValue:)) ?? .signage
            )
        }

        func reset() {
            value = StateOverride()
        }

        private func save() {
            defaults.set(value.liveStatus?.rawValue, forKey: Key.liveStatus)
            defaults.set(value.holdLoading, forKey: Key.holdLoading)
            defaults.set(value.forceEmpty, forKey: Key.forceEmpty)
            defaults.set(value.illustrations.rawValue, forKey: Key.illustrations)
        }

        private enum Key {
            static let liveStatus = "debug.forceLiveStatus"
            static let holdLoading = "debug.holdLoading"
            static let forceEmpty = "debug.forceEmpty"
            static let illustrations = "debug.illustrationSet"
        }
    }

#endif
