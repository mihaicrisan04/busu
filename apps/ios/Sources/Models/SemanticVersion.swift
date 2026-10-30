import Foundation

/// `major.minor.patch`; missing parts count as zero, anything else isn't a version.
struct SemanticVersion: Comparable, CustomStringConvertible {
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

    /// The version people talk about: "2" for a major release, "1.2" otherwise, never the patch.
    var short: String {
        minor == 0 && patch == 0 ? "\(major)" : "\(major).\(minor)"
    }

    var description: String {
        "\(major).\(minor).\(patch)"
    }

    static func < (lhs: SemanticVersion, rhs: SemanticVersion) -> Bool {
        (lhs.major, lhs.minor, lhs.patch) < (rhs.major, rhs.minor, rhs.patch)
    }

    /// This build's marketing version (`CFBundleShortVersionString`).
    static let current = SemanticVersion(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "") ?? SemanticVersion("0")!
}
