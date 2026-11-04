import Foundation

/// Which backend a build talks to. Selected by build configuration, never at
/// runtime — see `BUSU_ENVIRONMENT` in `project.yml`.
enum AppEnvironment: String {
    case development
    case production
}

/// Build-time configuration, declared per configuration in `project.yml` and
/// substituted into Info.plist. A missing or malformed entry is a project
/// misconfiguration rather than a runtime condition, so it fails loudly.
enum AppConfig {
    static let environment: AppEnvironment = {
        let raw = requiredString("BusuEnvironment")
        guard let environment = AppEnvironment(rawValue: raw) else {
            preconditionFailure("BusuEnvironment has unknown value '\(raw)'")
        }
        return environment
    }()

    static let convexURL: URL = {
        let raw = requiredString("BusuConvexURL")
        guard let url = URL(string: raw) else {
            preconditionFailure("BusuConvexURL is not a URL: '\(raw)'")
        }
        return url
    }()

    static let postHogKey = requiredString("BusuPostHogKey")
    static let sentryDSN = requiredString("BusuSentryDSN")

    /// RevenueCat's public SDK key; nil until BUSU-56 creates one, and Busu+
    /// purchases stay off.
    static let revenueCatKey = (Bundle.main.object(forInfoDictionaryKey: "BusuRevenueCatKey") as? String)
        .flatMap { $0.isEmpty ? nil : $0 }

    /// Commit the build came from; only builds made through the mise tasks have it.
    static let gitSHA = (Bundle.main.object(forInfoDictionaryKey: "BusuGitSHA") as? String)
        .flatMap { $0.isEmpty ? nil : $0 }

    private static func requiredString(_ key: String) -> String {
        guard
            let value = Bundle.main.object(forInfoDictionaryKey: key) as? String,
            !value.isEmpty
        else {
            preconditionFailure("Info.plist is missing \(key)")
        }
        return value
    }
}
