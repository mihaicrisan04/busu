import Foundation
import WidgetKit

/// What a widget (or its preview in Settings) shows at one moment.
struct BoardEntry: TimelineEntry {
    let date: Date
    let content: Content

    enum Content {
        case lines([Line])
        /// No saved timetable yet: the app hasn't run since installing the widget.
        case openApp
        /// Nothing picked and no favourite to fall back on.
        case chooseLine
    }

    struct Line {
        let shortName: String
        let columns: [Column]
    }

    struct Column {
        let terminal: String
        let board: DepartureBoard
    }
}

/// One line on a board, with the terminals it shows.
struct BoardSource {
    let line: String
    let terminals: [WidgetTimetable.Terminal]
}

extension BoardSource {
    /// A whole line: both terminals.
    init(_ line: WidgetTimetable.Line) {
        self.init(line: line.shortName, terminals: line.terminals)
    }

    /// Lines 25, 35, 24B and 9 every six minutes, for the gallery and placeholders.
    /// `shape` is the number of terminals per line.
    static func samples(shape: [Int]) -> [BoardSource] {
        let lines = [
            ("25", ["Clăbucet", "Snagov Nord"]), ("35", ["Zorilor", "P-ța Gării Noi"]),
            ("24B", ["Unirii", "VIVO!"]), ("9", ["Bucium", "P-ța Gării Sud"])
        ]
        let times = stride(from: 5 * 60, to: 23 * 60, by: 6).map { String(format: "%02d:%02d", $0 / 60, $0 % 60) }
        let days = Dictionary(uniqueKeysWithValues: ServiceDay.allCases.map { ($0.rawValue, times) })
        return zip(lines, shape).map { line, count in
            BoardSource(line: line.0, terminals: line.1.prefix(count).map { .init(name: $0, departures: days) })
        }
    }
}

extension BoardEntry {
    init(sources: [BoardSource], at date: Date, family: WidgetFamily) {
        let rows = family.boardRows(lines: sources.count)
        self.init(date: date, content: .lines(sources.map { source in
            Line(shortName: source.line, columns: source.terminals.map {
                Column(
                    terminal: TerminalName.display($0.name),
                    board: DepartureBoard(terminal: $0, at: date, rows: rows)
                )
            })
        }))
    }
}

extension WidgetFamily {
    /// Rows a column has room for, the departed row included.
    func boardRows(lines: Int) -> Int {
        switch self {
        case .systemLarge: lines > 2 ? 4 : 12
        case .accessoryRectangular: 3
        case .accessoryCircular, .accessoryInline: 2
        default: 4
        }
    }
}

extension WidgetTimetable {
    /// The picked lines, with unpicked slots filled by the newest favourites not
    /// already on the board, then by `defaultLine`.
    func lines(picked: [String?]) -> [Line] {
        let fallbacks = favorites.contains(Self.defaultLine) ? favorites : favorites + [Self.defaultLine]
        var spare = fallbacks.filter { !picked.contains($0) }.makeIterator()
        return picked.compactMap { $0 ?? spare.next() }.compactMap(line)
    }
}
