import Foundation

extension Bundle {
    /// An Info.plist value every build sets (`project.yml`): missing is a broken build.
    func requiredString(_ key: String) -> String {
        guard let value = object(forInfoDictionaryKey: key) as? String, !value.isEmpty else {
            preconditionFailure("Info.plist is missing \(key)")
        }
        return value
    }
}
