import Foundation

/// `busu://station/<stopId>?from=<opener>` (`busu-dev://` on dev builds): a
/// station widget or Live Activity opening the app on that station's sheet.
enum StationLink {
    static let scheme = Bundle.main.requiredString("BusuURLScheme")

    /// What the tap came from, for analytics.
    enum Opener: String {
        case widget
        case liveActivity = "live_activity"
    }

    struct Target: Equatable {
        let stopId: Int
        let opener: Opener
    }

    static func url(stopId: Int, from opener: Opener) -> URL {
        var components = URLComponents()
        components.scheme = scheme
        components.host = "station"
        components.path = "/\(stopId)"
        components.queryItems = [URLQueryItem(name: "from", value: opener.rawValue)]
        return components.url!
    }

    /// A widget with no station to open: Busu still knows it came from one.
    static let widget = URL(string: "\(scheme)://widget")!

    /// A widget or Live Activity still showing a snapshot drawn before `from`
    /// existed sends none: it counts as a widget's.
    static func target(in url: URL) -> Target? {
        guard url.scheme == scheme, url.host() == "station", let stopId = Int(url.lastPathComponent) else { return nil }
        return Target(stopId: stopId, opener: url.queryValue("from").flatMap(Opener.init) ?? .widget)
    }
}
