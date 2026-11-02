import Foundation

/// Every line's timetable, as the widgets read it: offline, from the App Group
/// container. The app writes it (`WidgetTimetableSync`); the extension only reads.
struct WidgetTimetable: Codable {
    var updatedAt: Date
    var lines: [Line]
    /// Favourite line names, newest first: the line pickers list them first and
    /// unset widgets fall back on them. Saved apart from the (large) timetable
    /// file, so a favourite toggle is a tiny write.
    var favorites: [String] = []

    private enum CodingKeys: String, CodingKey {
        case updatedAt, lines
    }

    /// One line and its two terminals, in scraped order (in, then out).
    struct Line: Codable {
        let shortName: String
        let terminals: [Terminal]
    }

    /// Departures from one terminal, keyed by `ServiceDay` raw value.
    struct Terminal: Codable {
        let name: String
        let departures: [String: [String]]

        func departures(on day: ServiceDay) -> [Departure] {
            (departures[day.rawValue] ?? []).departures
        }
    }

    /// What a widget shows before you pick a line or have a favourite: one of
    /// Cluj's busiest lines, so a fresh widget is never empty.
    static let defaultLine = "25"

    func line(_ shortName: String) -> Line? {
        lines.first { $0.shortName == shortName }
    }

    /// Favourites first, then every other line in natural order (2, 9, 24B, 35).
    var pickerOrder: [Line] {
        let favoriteLines = favorites.compactMap(line)
        let others = lines
            .filter { !favorites.contains($0.shortName) }
            .sorted { $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending }
        return favoriteLines + others
    }
}

/// The timetable file in the App Group container shared by the app and the widgets.
enum WidgetTimetableStore {
    static let appGroup: String = {
        guard let group = Bundle.main.object(forInfoDictionaryKey: "BusuAppGroup") as? String, !group.isEmpty else {
            preconditionFailure("Info.plist is missing BusuAppGroup")
        }
        return group
    }()

    private static var fileURL: URL? {
        FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: appGroup)?
            .appendingPathComponent("widget-timetable.json")
    }

    private static let defaults = UserDefaults(suiteName: appGroup)
    private static let favoritesKey = "widget.favorites"

    static var favorites: [String] {
        get { defaults?.stringArray(forKey: favoritesKey) ?? [] }
        set { defaults?.set(newValue, forKey: favoritesKey) }
    }

    /// When the timetable file was last written, without reading it.
    static var savedAt: Date? {
        guard let path = fileURL?.path else { return nil }
        return (try? FileManager.default.attributesOfItem(atPath: path))?[.modificationDate] as? Date
    }

    static func load() -> WidgetTimetable? {
        guard let url = fileURL, let data = try? Data(contentsOf: url),
              var timetable = try? JSONDecoder().decode(WidgetTimetable.self, from: data)
        else { return nil }
        timetable.favorites = favorites
        return timetable
    }

    static func save(_ timetable: WidgetTimetable) throws {
        guard let url = fileURL else { throw MissingContainer() }
        try JSONEncoder().encode(timetable).write(to: url, options: .atomic)
    }

    struct MissingContainer: Error {}
}
