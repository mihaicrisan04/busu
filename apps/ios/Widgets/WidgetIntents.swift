import AppIntents
import WidgetKit

/// A line in the widget pickers: favourites first, then every line.
struct LineEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Line"
    static let defaultQuery = LineQuery()

    let id: String
    let terminals: String

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(
            title: LocalizedStringResource(stringLiteral: id),
            subtitle: LocalizedStringResource(stringLiteral: terminals)
        )
    }

    init(_ line: WidgetTimetable.Line) {
        id = line.shortName
        terminals = line.terminals.map { TerminalName.display($0.name) }.joined(separator: " – ")
    }

    /// A picked line the saved timetable doesn't know (yet) keeps its id, so the
    /// widget's configuration survives a timetable refresh.
    init(id: String) {
        self.id = id
        terminals = ""
    }
}

struct LineQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [LineEntity] {
        let timetable = WidgetTimetableStore.load()
        return identifiers.map { id in timetable?.line(id).map(LineEntity.init) ?? LineEntity(id: id) }
    }

    func suggestedEntities() async throws -> [LineEntity] {
        (WidgetTimetableStore.load()?.pickerOrder ?? []).map(LineEntity.init)
    }

    func entities(matching string: String) async throws -> [LineEntity] {
        try await suggestedEntities().filter {
            $0.id.localizedCaseInsensitiveContains(string) || $0.terminals.localizedCaseInsensitiveContains(string)
        }
    }
}

/// A line together with the terminal it leaves from ("35 · Zorilor"): one picker
/// for the single-column widgets instead of a terminal picker that depends on the line.
struct LineTerminalEntity: AppEntity {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Line"
    static let defaultQuery = LineTerminalQuery()

    let line: String
    let index: Int
    let terminal: String

    var id: String {
        "\(line)#\(index)"
    }

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: LocalizedStringResource(stringLiteral: "\(line) · \(terminal)"))
    }

    init(line: String, index: Int, terminal: String) {
        self.line = line
        self.index = index
        self.terminal = terminal
    }

    init?(id: String, timetable: WidgetTimetable?) {
        let parts = id.split(separator: "#")
        guard parts.count == 2, let index = Int(parts[1]) else { return nil }
        let line = String(parts[0])
        let name = timetable?.line(line)?.terminals[safe: index]?.name
        self.init(line: line, index: index, terminal: name.map(TerminalName.display) ?? "")
    }
}

struct LineTerminalQuery: EntityStringQuery {
    func entities(for identifiers: [String]) async throws -> [LineTerminalEntity] {
        let timetable = WidgetTimetableStore.load()
        return identifiers.compactMap { LineTerminalEntity(id: $0, timetable: timetable) }
    }

    func suggestedEntities() async throws -> [LineTerminalEntity] {
        (WidgetTimetableStore.load()?.pickerOrder ?? []).flatMap { line in
            line.terminals.indices.map {
                LineTerminalEntity(
                    line: line.shortName, index: $0, terminal: TerminalName.display(line.terminals[$0].name)
                )
            }
        }
    }

    func entities(matching string: String) async throws -> [LineTerminalEntity] {
        try await suggestedEntities().filter {
            $0.line.localizedCaseInsensitiveContains(string) || $0.terminal.localizedCaseInsensitiveContains(string)
        }
    }
}

// MARK: - Configurations

/// The lines and terminals a configuration shows. Unset pickers fall back to the
/// newest favourites, so a widget is useful the moment it lands on the screen.
protocol BoardIntent: WidgetConfigurationIntent {
    func sources(in timetable: WidgetTimetable) -> [BoardSource]
    /// Terminals per line, for the gallery sample.
    static var sampleShape: [Int] { get }
}

struct TerminalWidgetIntent: BoardIntent {
    static let title: LocalizedStringResource = "Line and terminal"
    static let description = IntentDescription("Departures of a line from the terminal you pick.")
    static let sampleShape = [1]

    @Parameter(title: "Line")
    var departure: LineTerminalEntity?

    func sources(in timetable: WidgetTimetable) -> [BoardSource] {
        let line = departure?.line ?? timetable.favorites.first ?? WidgetTimetable.defaultLine
        let index = departure?.index ?? 0
        guard let found = timetable.line(line), let terminal = found.terminals[safe: index] else { return [] }
        return [BoardSource(line: line, terminals: [terminal])]
    }
}

struct LineWidgetIntent: BoardIntent {
    static let title: LocalizedStringResource = "Line"
    static let description = IntentDescription("Departures of a line from both terminals.")
    static let sampleShape = [2]

    @Parameter(title: "Line")
    var line: LineEntity?

    func sources(in timetable: WidgetTimetable) -> [BoardSource] {
        timetable.lines(picked: [line?.id]).map(BoardSource.init)
    }
}

struct TwoLinesWidgetIntent: BoardIntent {
    static let title: LocalizedStringResource = "Two lines"
    static let description = IntentDescription("Departures of two lines from both terminals.")
    static let sampleShape = [2, 2]

    @Parameter(title: "First line")
    var first: LineEntity?

    @Parameter(title: "Second line")
    var second: LineEntity?

    func sources(in timetable: WidgetTimetable) -> [BoardSource] {
        timetable.lines(picked: [first?.id, second?.id]).map(BoardSource.init)
    }
}

struct FourLinesWidgetIntent: BoardIntent {
    static let title: LocalizedStringResource = "Four lines"
    static let description = IntentDescription("Departures of four lines from both terminals.")
    static let sampleShape = [2, 2, 2, 2]

    @Parameter(title: "First line")
    var first: LineEntity?

    @Parameter(title: "Second line")
    var second: LineEntity?

    @Parameter(title: "Third line")
    var third: LineEntity?

    @Parameter(title: "Fourth line")
    var fourth: LineEntity?

    func sources(in timetable: WidgetTimetable) -> [BoardSource] {
        timetable.lines(picked: [first?.id, second?.id, third?.id, fourth?.id]).map(BoardSource.init)
    }
}

extension Array {
    subscript(safe index: Int) -> Element? {
        indices.contains(index) ? self[index] : nil
    }
}
