import SwiftUI
import WidgetKit

/// Widget type: SF Rounded, no colour. The line number is the heaviest thing on
/// the board, the terminal a small grey caption, the times a fixed-width column.
/// The widget boards' type: the rounded system font at fixed sizes.
enum BoardType {
    static func rounded(_ size: CGFloat, _ weight: Font.Weight) -> Font {
        .system(size: size, weight: weight, design: .rounded)
    }

    static func number(_ size: CGFloat = 19) -> Font {
        rounded(size, .heavy)
    }

    static let terminal = rounded(10.5, .bold)

    static func time(_ size: CGFloat = 14, weight: Font.Weight = .bold) -> Font {
        rounded(size, weight).monospacedDigit()
    }
}

/// A widget board for any family. The widget passes its environment family; the
/// Settings gallery passes the one it previews.
struct BoardView: View {
    let entry: BoardEntry
    let family: WidgetFamily

    var body: some View {
        switch entry.content {
        case let .lines(lines):
            switch family {
            case .accessoryCircular: CircularBoard(line: lines[0])
            case .accessoryRectangular: RectangularBoard(line: lines[0])
            case .accessoryInline: InlineBoard(line: lines[0])
            default: SystemBoard(lines: lines, family: family)
            }
        case .openApp:
            BoardMessage(title: "Open Busu", detail: "Open the app once to load the timetables.", family: family)
        case .chooseLine:
            BoardMessage(title: "Choose a line", detail: "Touch and hold the widget, then Edit Widget.", family: family)
        case let .locked(setup):
            switch family {
            case .accessoryCircular: LockedCircularBoard(line: setup.lines.first ?? "")
            case .accessoryRectangular: LockedRectangularBoard(title: setup.shortTitle)
            case .accessoryInline: LockedInlineBoard(line: setup.lines.first ?? "")
            case .systemSmall: LockedBoard(title: setup.title, message: .widgetsLocked, size: .small)
            case .systemLarge: LockedBoard(title: setup.title, message: .widgetsLocked, size: .large)
            default: LockedBoard(title: setup.title, message: .widgetsLocked, size: .medium)
            }
        }
    }
}

// MARK: - Home screen

/// One line alone, two side by side, or four in a two-by-two grid.
private struct SystemBoard: View {
    let lines: [BoardEntry.Line]
    let family: WidgetFamily

    var body: some View {
        if lines.count > 2 {
            VStack(spacing: 10) {
                row(Array(lines.prefix(2)), numberSize: 17, timeSize: 13)
                Divider()
                row(Array(lines.dropFirst(2)), numberSize: 17, timeSize: 13)
            }
        } else if lines.count == 2 {
            let large = family == .systemLarge
            row(lines, numberSize: large ? 19 : 17, timeSize: large ? 14 : 13)
        } else if let line = lines.first {
            LineStack(line: line, numberSize: 19, timeSize: 14, reservesTwoLines: false)
        }
    }

    private func row(_ lines: [BoardEntry.Line], numberSize: CGFloat, timeSize: CGFloat) -> some View {
        HStack(alignment: .top, spacing: 10) {
            ForEach(Array(lines.enumerated()), id: \.offset) { index, line in
                if index > 0 {
                    Divider()
                }
                LineStack(line: line, numberSize: numberSize, timeSize: timeSize, reservesTwoLines: true)
            }
        }
    }
}

/// The Stack layout: number, then each terminal's column side by side.
private struct LineStack: View {
    let line: BoardEntry.Line
    let numberSize: CGFloat
    let timeSize: CGFloat
    let reservesTwoLines: Bool

    var body: some View {
        VStack(spacing: 2) {
            Text(verbatim: line.shortName)
                .font(BoardType.number(numberSize))
            HStack(alignment: .top, spacing: reservesTwoLines ? 6 : 10) {
                ForEach(Array(line.columns.enumerated()), id: \.offset) { index, column in
                    if index > 0, !reservesTwoLines {
                        Divider()
                    }
                    VStack(spacing: 8) {
                        Text(verbatim: column.terminal)
                            .font(BoardType.terminal)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .lineLimit(2, reservesSpace: reservesTwoLines)
                        TimesColumn(board: column.board, size: timeSize)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
        }
        .frame(maxWidth: .infinity)
    }
}

/// The bus that just left in light grey, the next one heavy, the rest grey.
private struct TimesColumn: View {
    let board: DepartureBoard
    let size: CGFloat

    var body: some View {
        VStack(spacing: 1) {
            if board.departed == nil, board.upcoming.isEmpty {
                Text(verbatim: "—")
                    .font(BoardType.time(size))
                    .foregroundStyle(.tertiary)
            }
            if let departed = board.departed {
                Text(verbatim: departed.text)
                    .font(BoardType.time(size))
                    .foregroundStyle(.tertiary)
            }
            ForEach(Array(board.upcoming.enumerated()), id: \.offset) { index, departure in
                Text(verbatim: departure.text)
                    .font(BoardType.time(size, weight: index == 0 ? .heavy : .bold))
                    .foregroundStyle(index == 0 ? HierarchicalShapeStyle.primary : .secondary)
            }
        }
    }
}

/// A board with nothing to show yet: what's missing and how to fix it.
struct BoardMessage: View {
    let title: LocalizedStringKey
    let detail: LocalizedStringKey
    let family: WidgetFamily

    var body: some View {
        switch family {
        case .accessoryInline, .accessoryCircular:
            Text(verbatim: "Busu")
        default:
            VStack(spacing: 4) {
                Text(title)
                    .font(BoardType.rounded(15, .heavy))
                if family != .accessoryRectangular {
                    Text(detail)
                        .font(BoardType.rounded(11, .bold))
                        .foregroundStyle(.secondary)
                }
            }
            .multilineTextAlignment(.center)
        }
    }
}

// MARK: - Lock screen

private extension BoardEntry.Line {
    var firstColumn: BoardEntry.Column? {
        columns.first
    }

    var next: [Departure] {
        firstColumn?.board.upcoming ?? []
    }
}

private struct CircularBoard: View {
    let line: BoardEntry.Line

    var body: some View {
        ZStack {
            AccessoryWidgetBackground()
            VStack(spacing: 1) {
                Text(verbatim: line.shortName)
                    .font(BoardType.number(16))
                    .minimumScaleFactor(0.6)
                Text(verbatim: line.next.first?.text ?? "—")
                    .font(BoardType.time(12))
            }
            .padding(4)
        }
    }
}

private struct RectangularBoard: View {
    let line: BoardEntry.Line

    var body: some View {
        VStack(spacing: 3) {
            HStack(spacing: 4) {
                Text(verbatim: line.shortName)
                    .font(BoardType.number(15))
                Text(verbatim: line.firstColumn?.terminal ?? "")
                    .font(.system(size: 12, weight: .bold, design: .rounded))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            HStack(spacing: 10) {
                ForEach(Array(line.next.prefix(2).enumerated()), id: \.offset) { index, departure in
                    Text(verbatim: departure.text)
                        .font(BoardType.time(15, weight: index == 0 ? .heavy : .bold))
                        .foregroundStyle(index == 0 ? HierarchicalShapeStyle.primary : .secondary)
                }
            }
        }
        .frame(maxWidth: .infinity)
    }
}

private struct InlineBoard: View {
    let line: BoardEntry.Line

    var body: some View {
        let parts = [line.shortName, line.firstColumn?.terminal, line.next.first.map { "· \($0.text)" }]
        Text(verbatim: parts.compactMap { $0 }.joined(separator: " "))
    }
}
