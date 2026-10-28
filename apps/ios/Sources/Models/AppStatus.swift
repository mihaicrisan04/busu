import Foundation

/// `busu-cluj.app/status.json`, the remote switch for the app gate. Served by
/// the landing site, so it stays up while the backend is down for maintenance.
struct AppStatus: Decodable, Equatable {
    struct MinVersion: Decodable, Equatable {
        var ios: String?
    }

    struct Message: Decodable, Equatable {
        var ro: String?
        var en: String?

        /// The message in the app's language (English for anything but Romanian);
        /// nil when that one is missing or blank, so the screen says its generic line.
        func text(for language: String) -> String? {
            let text = language == "ro" ? ro : en
            return text.flatMap { $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : $0 }
        }
    }

    struct Maintenance: Decodable, Equatable {
        var active: Bool
        /// ISO 8601. A malformed one is dropped rather than failing the whole file.
        var until: String?
        var message: Message?

        var untilDate: Date? {
            until.flatMap { Self.iso.date(from: $0) ?? Self.isoFractional.date(from: $0) }
        }

        private static let iso = ISO8601DateFormatter()
        private static let isoFractional: ISO8601DateFormatter = {
            let formatter = ISO8601DateFormatter()
            formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
            return formatter
        }()
    }

    var minVersion: MinVersion?
    var maintenance: Maintenance?

    /// Update required beats maintenance; a missing or unreadable field gates nothing.
    func screen(appVersion: String, language: String, now: Date = .now) -> AppGateScreen? {
        if let required = minVersion?.ios.flatMap(SemanticVersion.init),
           let current = SemanticVersion(appVersion),
           current < required {
            return .updateRequired
        }
        if let maintenance, maintenance.active {
            return .maintenance(
                message: maintenance.message?.text(for: language),
                until: maintenance.untilDate.flatMap { $0 > now ? $0 : nil }
            )
        }
        return nil
    }

    /// Fails open: bytes that don't decode gate nothing.
    static func screen(for data: Data, appVersion: String, language: String, now: Date = .now) -> AppGateScreen? {
        (try? JSONDecoder().decode(AppStatus.self, from: data))?
            .screen(appVersion: appVersion, language: language, now: now)
    }
}

/// What blocks the app, if anything.
enum AppGateScreen: Equatable {
    case updateRequired
    case maintenance(message: String?, until: Date?)
}

/// `major.minor.patch`; missing parts count as zero, anything else isn't a version.
struct SemanticVersion: Comparable {
    let major: Int
    let minor: Int
    let patch: Int

    init?(_ string: String) {
        let parts = string.split(separator: ".", omittingEmptySubsequences: false)
        let numbers = parts.compactMap { part in part.allSatisfy { $0.isASCII && $0.isNumber } ? Int(part) : nil }
        guard (1 ... 3).contains(parts.count), numbers.count == parts.count else {
            return nil
        }
        let padded = numbers + Array(repeating: 0, count: 3 - numbers.count)
        (major, minor, patch) = (padded[0], padded[1], padded[2])
    }

    static func < (lhs: SemanticVersion, rhs: SemanticVersion) -> Bool {
        (lhs.major, lhs.minor, lhs.patch) < (rhs.major, rhs.minor, rhs.patch)
    }
}
