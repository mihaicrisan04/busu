import Combine
import ConvexMobile
import Foundation

/// How a single bus is drawn on the map. The interchange seam for marker styles:
/// add a case + a layout branch in `VehicleAnnotationView` and it's wired
/// everywhere that iterates `allCases`.
enum VehiclePinStyle: String, CaseIterable, Identifiable {
    case minimal // circle + number (default)
    case detailed // rounded rect + mode icon + number

    var id: String {
        rawValue
    }

    var label: String {
        switch self {
        case .minimal: "Number only"
        case .detailed: "Icon + number"
        }
    }
}

/// App-wide user settings, backed by Convex `userPreferences` (keyed by the
/// install's `DeviceIdentity` today, by Clerk user once auth lands). Reads come
/// from a realtime subscription; writes are optimistic and mirrored to a
/// `UserDefaults` cache, so the UI is instant and correct offline / first launch.
@MainActor
final class AppSettings: ObservableObject {
    /// Drives every bus marker on the map. Mutating it from the UI writes through
    /// to Convex; remote changes flow back in via the subscription.
    @Published var vehiclePinStyle: VehiclePinStyle {
        didSet {
            guard !isApplyingRemote, oldValue != vehiclePinStyle else { return }
            cache(vehiclePinStyle)
            push(detailedBusMarkers: vehiclePinStyle == .detailed)
        }
    }

    /// Toggle bridge over the enum so the settings UI stays a simple switch while
    /// the model remains extensible.
    var detailedPins: Bool {
        get { vehiclePinStyle == .detailed }
        set { vehiclePinStyle = newValue ? .detailed : .minimal }
    }

    private let convex = ConvexService.shared.client
    private let defaults = UserDefaults.standard
    private let cacheKey = "pref.detailedBusMarkers"

    private var subscriptionTask: Task<Void, Never>?
    /// True while applying a server value into `vehiclePinStyle`, so `didSet`
    /// doesn't echo it straight back as a redundant mutation.
    private var isApplyingRemote = false
    /// Local writes in flight. While > 0 the optimistic local value is
    /// authoritative and we ignore subscription echoes (which can still carry the
    /// pre-write state until the mutation lands).
    private var pendingWrites = 0

    init() {
        // start from the cached value for an instant, offline-correct first paint
        let cached = UserDefaults.standard.bool(forKey: cacheKey)
        vehiclePinStyle = cached ? .detailed : .minimal
    }

    /// Subscribe to this install's preferences; reconnects on failure. Idempotent.
    func start() {
        guard subscriptionTask == nil else { return }
        subscriptionTask = Task { [weak self] in
            guard let self else { return }
            let args: [String: ConvexEncodable?] = ["deviceId": DeviceIdentity.current]
            while !Task.isCancelled {
                do {
                    for try await prefs in convex
                        .subscribe(to: "userPreferences:get", with: args, yielding: UserPreferencesDTO.self)
                        .values {
                        apply(prefs)
                    }
                } catch {
                    print("❌ Preferences subscription failed: \(error)")
                }
                guard !Task.isCancelled else { break }
                try? await Task.sleep(for: .seconds(2))
            }
        }
    }

    // MARK: - Remote → local

    private func apply(_ prefs: UserPreferencesDTO) {
        guard pendingWrites == 0 else { return } // a local write is authoritative
        let style: VehiclePinStyle = prefs.detailedBusMarkers ? .detailed : .minimal
        guard style != vehiclePinStyle else { return }
        isApplyingRemote = true
        vehiclePinStyle = style
        isApplyingRemote = false
        cache(style)
    }

    // MARK: - Local → remote

    private func push(detailedBusMarkers value: Bool) {
        pendingWrites += 1
        Task { [weak self] in
            guard let self else { return }
            defer { pendingWrites -= 1 }
            do {
                try await convex.mutation(
                    "userPreferences:set",
                    with: ["deviceId": DeviceIdentity.current, "detailedBusMarkers": value]
                )
            } catch {
                print("❌ Failed to save preference: \(error)")
            }
        }
    }

    private func cache(_ style: VehiclePinStyle) {
        defaults.set(style == .detailed, forKey: cacheKey)
    }
}
