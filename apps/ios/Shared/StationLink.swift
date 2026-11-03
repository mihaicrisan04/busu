import Foundation

/// `busu://station/<stopId>` (`busu-dev://` on dev builds): a station widget or
/// Live Activity opening the app on that station's sheet.
enum StationLink {
    static let scheme: String = {
        guard let scheme = Bundle.main.object(forInfoDictionaryKey: "BusuURLScheme") as? String, !scheme.isEmpty else {
            preconditionFailure("Info.plist is missing BusuURLScheme")
        }
        return scheme
    }()

    static func url(stopId: Int) -> URL {
        URL(string: "\(scheme)://station/\(stopId)")!
    }

    static func stopId(in url: URL) -> Int? {
        guard url.scheme == scheme, url.host() == "station" else { return nil }
        return Int(url.lastPathComponent)
    }
}
