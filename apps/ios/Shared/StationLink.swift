import Foundation

/// `busu://station/<stopId>`: a station widget or Live Activity opening the app
/// on that station's sheet. The system hands a widget's URL to its own app, so
/// the scheme needs no registration.
enum StationLink {
    static func url(stopId: Int) -> URL {
        URL(string: "busu://station/\(stopId)")!
    }

    static func stopId(in url: URL) -> Int? {
        guard url.scheme == "busu", url.host() == "station" else { return nil }
        return Int(url.lastPathComponent)
    }
}
