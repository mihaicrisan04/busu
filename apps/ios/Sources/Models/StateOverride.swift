import Foundation
import Observation

/// A loading, empty, night, offline or app gate state, or the Vinerea Verde
/// green, pinned in place so it can be reviewed on a device. Only Debug builds can set one (Settings →
/// Developer); Release always reads the empty override and runs on real data.
struct StateOverride: Equatable {
    /// Shown instead of the real live status. Nil follows the real one.
    var liveStatus: LiveStatus?
    /// Skeletons and the loading pill stay up after data arrives.
    var holdLoading = false
    /// Stations have no arrivals, favourites are hidden, lines have no timetable.
    var forceEmpty = false
    /// Which illustration family the empty states draw.
    var illustrations = IllustrationSet.signage
    /// The app gate shown whatever `status.json` says. Never persisted: the gate
    /// covers Settings, so a relaunch is the way back.
    var appGate: AppGateOverride?
    /// Where the app gate reads `status.json` from. Empty reads busu-cluj.app.
    var statusURL = ""
    /// The brand tone worn whatever the day. Nil follows the day.
    var brandTone: BrandTone?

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

/// How a line's page shows its timetable. Debug builds pick it in Settings →
/// Developer; Release always ships `shipping`.
enum TimetableStyle: String, CaseIterable {
    /// Wheels driven by the day switcher.
    case wheels
    /// Today's wheels over the day-tabbed hour/minutes grid.
    case classic

    static let shipping = TimetableStyle.wheels

    @MainActor static var current: TimetableStyle {
        #if DEBUG
            DebugOverrides.shared.timetableStyle
        #else
            shipping
        #endif
    }

    /// The hour rail under the wheels. Release never shows it: too much
    /// sliding at once. Debug builds turn it on in Settings → Developer.
    @MainActor static var showsHourRail: Bool {
        #if DEBUG
            DebugOverrides.shared.showsHourRail
        #else
            false
        #endif
    }
}

/// The app gate screens Settings → Developer can force.
enum AppGateOverride: CaseIterable {
    case updateRequired
    case maintenance

    /// Maintenance shows a sample ETA: the full hour after next.
    func screen(now: Date = .now) -> AppGateScreen {
        switch self {
        case .updateRequired:
            .updateRequired
        case .maintenance:
            .maintenance(message: nil, until: Calendar.current.dateInterval(of: .hour, for: now)?.end.addingTimeInterval(3600))
        }
    }
}

#if DEBUG

    /// The persisted switches behind `StateOverride.current`.
    @MainActor @Observable
    final class DebugOverrides {
        static let shared = DebugOverrides()

        var value: StateOverride {
            didSet {
                save()
                BrandTheme.shared.forcedTone = value.brandTone
            }
        }

        /// Metres per point below which every bus is its own marker; the map
        /// re-clusters as it changes.
        var soloCutoff: Double {
            didSet { defaults.set(soloCutoff, forKey: Key.soloCutoff) }
        }

        /// The map shows its zoom readout.
        var showsMapScale: Bool {
            didSet { defaults.set(showsMapScale, forKey: Key.showsMapScale) }
        }

        /// Schedules leaves the starred stations out, to compare its scrolling.
        var hidesScheduleStations: Bool {
            didSet { defaults.set(hidesScheduleStations, forKey: Key.hidesScheduleStations) }
        }

        /// Outside `value` so "Reset all" keeps it.
        var timetableStyle: TimetableStyle {
            didSet { defaults.set(timetableStyle.rawValue, forKey: Key.timetableStyle) }
        }

        /// The wheels show the hour rail. Outside `value`, like the style.
        var showsHourRail: Bool {
            didSet { defaults.set(showsHourRail, forKey: Key.showsHourRail) }
        }

        static let shippingSoloCutoff = VehicleClusterEngine().soloBelowMetersPerPoint

        private let defaults = UserDefaults.standard

        private init() {
            value = StateOverride(
                liveStatus: defaults.string(forKey: Key.liveStatus).flatMap(LiveStatus.init(rawValue:)),
                holdLoading: defaults.bool(forKey: Key.holdLoading),
                forceEmpty: defaults.bool(forKey: Key.forceEmpty),
                illustrations: defaults.string(forKey: Key.illustrations).flatMap(IllustrationSet.init(rawValue:)) ?? .signage,
                statusURL: defaults.string(forKey: Key.statusURL) ?? "",
                brandTone: defaults.string(forKey: Key.brandTone).flatMap(BrandTone.init(rawValue:))
            )
            soloCutoff = defaults.object(forKey: Key.soloCutoff) as? Double ?? Self.shippingSoloCutoff
            showsMapScale = defaults.bool(forKey: Key.showsMapScale)
            hidesScheduleStations = defaults.bool(forKey: Key.hidesScheduleStations)
            timetableStyle = defaults.string(forKey: Key.timetableStyle).flatMap(TimetableStyle.init(rawValue:)) ?? .shipping
            showsHourRail = defaults.bool(forKey: Key.showsHourRail)
            BrandTheme.shared.forcedTone = value.brandTone
        }

        func reset() {
            value = StateOverride()
        }

        private func save() {
            defaults.set(value.liveStatus?.rawValue, forKey: Key.liveStatus)
            defaults.set(value.holdLoading, forKey: Key.holdLoading)
            defaults.set(value.forceEmpty, forKey: Key.forceEmpty)
            defaults.set(value.illustrations.rawValue, forKey: Key.illustrations)
            defaults.set(value.statusURL, forKey: Key.statusURL)
            defaults.set(value.brandTone?.rawValue, forKey: Key.brandTone)
        }

        private enum Key {
            static let liveStatus = "debug.forceLiveStatus"
            static let holdLoading = "debug.holdLoading"
            static let forceEmpty = "debug.forceEmpty"
            static let illustrations = "debug.illustrationSet"
            static let statusURL = "debug.statusURL"
            static let brandTone = "debug.brandTone"
            static let soloCutoff = "debug.soloCutoff"
            static let showsMapScale = "debug.showsMapScale"
            static let hidesScheduleStations = "debug.hidesScheduleStations"
            static let timetableStyle = "debug.timetableStyle"
            static let showsHourRail = "debug.showsHourRail"
        }
    }

#endif
