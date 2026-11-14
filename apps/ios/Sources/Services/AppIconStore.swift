import Observation
import UIKit

/// The icon on the Home Screen (BUSU-60). The system remembers the choice;
/// this mirrors it for the views and switches it.
@MainActor @Observable
final class AppIconStore {
    static let shared = AppIconStore(
        systemIcon: UIApplication.shared.alternateIconName,
        setSystemIcon: { try await UIApplication.shared.setAlternateIconName($0) },
        confirmedAccess: { await PlusStore.shared.confirmedAccess() }
    )

    private(set) var current: AppIcon
    private var isSwitching = false
    private let setSystemIcon: @MainActor (String?) async throws -> Void
    private let confirmedAccess: @MainActor () async -> PlusAccess?

    init(
        systemIcon: String?,
        setSystemIcon: @escaping @MainActor (String?) async throws -> Void,
        confirmedAccess: @escaping @MainActor () async -> PlusAccess?
    ) {
        current = AppIcon.named(systemIcon)
        self.setSystemIcon = setSystemIcon
        self.confirmedAccess = confirmedAccess
    }

    /// Someone picked `icon`. iOS confirms the change with its own alert.
    func select(_ icon: AppIcon) async {
        guard icon != current, await wear(icon) else { return }
        Telemetry.track(.settingChanged(name: "app_icon", value: icon.id))
    }

    /// Back to the standard icon once the store says the current one's access
    /// is gone. Only works while the app is on screen, so it runs on every
    /// activation.
    func reconcile() async {
        guard current != .standard, let access = await confirmedAccess() else { return }
        let kept = current.kept(with: access)
        if kept != current {
            await wear(kept)
        }
    }

    @discardableResult
    private func wear(_ icon: AppIcon) async -> Bool {
        guard !isSwitching else { return false }
        isSwitching = true
        defer { isSwitching = false }
        do {
            try await setSystemIcon(icon.alternateName)
            current = icon
            return true
        } catch {
            Telemetry.report(error, "appIcon.set")
            return false
        }
    }
}
