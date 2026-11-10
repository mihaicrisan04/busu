import Foundation
import Observation

/// Whether the app is blocked by an update-required or maintenance screen, read
/// from `status.json` at launch, on every return to the foreground, when the
/// live status turns offline, and every minute while maintenance is up. An
/// unreachable or unreadable file never blocks the app; a failed re-check only
/// keeps a maintenance screen that is already up.
@MainActor @Observable
final class AppGate {
    static let shared = AppGate()

    static let statusURL = URL(string: "https://busu-cluj.app/status.json")!
    static let storeURL = URL(string: "https://apps.apple.com/app/id6826124052")!
    static let maintenancePollInterval: Duration = .seconds(60)

    private(set) var isChecking = false
    private var fetched: AppGateScreen? {
        didSet { pollWhileInMaintenance() }
    }

    private var poll: Task<Void, Never>?

    private init() {}

    var screen: AppGateScreen? {
        StateOverride.current.appGate?.screen() ?? fetched
    }

    func check() async {
        guard !isChecking, !E2EFixtures.isOn else { return }
        isChecking = true
        defer { isChecking = false }
        let request = URLRequest(url: Self.currentStatusURL, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 10)
        guard let (data, response) = try? await URLSession.shared.data(for: request),
              (response as? HTTPURLResponse)?.statusCode == 200
        else {
            // a blip mid-maintenance keeps the screen up; anywhere else, fail open
            if case .maintenance = fetched {
                return
            }
            fetched = nil
            return
        }
        fetched = AppStatus.screen(for: data, appVersion: Self.appVersion, language: Self.language)
    }

    private func pollWhileInMaintenance() {
        guard case .maintenance = fetched else {
            poll?.cancel()
            poll = nil
            return
        }
        guard poll == nil else { return }
        poll = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(for: Self.maintenancePollInterval)
                guard !Task.isCancelled else { return }
                await self?.check()
            }
        }
    }

    private static var currentStatusURL: URL {
        let override = StateOverride.current.statusURL.trimmingCharacters(in: .whitespaces)
        return override.isEmpty ? statusURL : URL(string: override) ?? statusURL
    }

    private static var appVersion: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
    }

    private static var language: String {
        Bundle.main.preferredLocalizations.first ?? "en"
    }
}
