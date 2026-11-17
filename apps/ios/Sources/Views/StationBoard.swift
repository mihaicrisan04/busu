import SwiftUI

/// A station's lines as a departure board, for a phone turned sideways: the
/// station and the clock on top, then one row per line+direction with minutes
/// to the next bus ("~22:58" once its position ages), or the scheduled clock
/// time ("~22:58" unless it's the published departure) when none is out.
/// Always dark, big rounded type, nothing else.
struct StationBoard: View {
    let title: String
    @ObservedObject var model: StopArrivalsModel
    /// Starred route ids, which lead as on the station sheet.
    var starred: Set<Int> = []

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    static let headerSize: CGFloat = 30
    static let rowSize: CGFloat = 40

    var body: some View {
        VStack(alignment: .leading, spacing: DS.Space.xl) {
            HStack(alignment: .firstTextBaseline, spacing: DS.Space.xl) {
                Text(title)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                Spacer(minLength: 0)
                TimelineView(.everyMinute) { context in
                    Text(verbatim: CityClock.string(context.date))
                        .monospacedDigit()
                        .foregroundStyle(.secondary)
                        .contentTransition(.numericText())
                        .animation(reduceMotion ? nil : DS.Motion.snappy, value: context.date)
                }
            }
            .font(.system(size: Self.headerSize, weight: .bold, design: .rounded))

            ScrollView {
                // live times age with the clock, so the rows read it too
                TimelineView(StationLine.clock) { context in
                    let lines = model.lines(at: context.date, starred: starred)
                    VStack(spacing: DS.Space.l) {
                        ForEach(lines) { line in
                            StationBoardRow(line: line)
                        }
                    }
                    .animation(reduceMotion ? nil : DS.Motion.snappy, value: lines)
                }
            }
            .scrollIndicators(.hidden)
        }
        .padding(.horizontal, DS.Space.xl)
        .padding(.top, DS.Space.l)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(.background)
        .environment(\.colorScheme, .dark)
        .fontDesign(.rounded)
        .statusBarHidden()
        .persistentSystemOverlays(.hidden)
    }
}

private struct StationBoardRow: View {
    let line: StationLine

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: DS.Space.xl) {
            Text(line.routeShortName)
                .font(LineNumber.font(size: StationBoard.rowSize))
                .foregroundStyle(lightPurple)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                .frame(width: StationBoard.rowSize * 2.5, alignment: .leading)
            Text(line.headsign)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
            Spacer(minLength: DS.Space.l)
            when
        }
        .font(.system(size: StationBoard.rowSize, weight: .semibold, design: .rounded))
        .accessibilityElement(children: .combine)
    }

    private var when: some View {
        WhenText(when: line.when) { Text($0 <= 0 ? String(localized: "now") : "\($0)′") }
            .fontWeight(line.arrival == nil ? nil : .heavy)
    }

    /// The board is always dark but keeps the light theme's purple.
    private var lightPurple: Color {
        Color(UIColor.forLine(routeType: line.routeType, shortName: line.routeShortName).resolvedColor(with: UITraitCollection(userInterfaceStyle: .light)))
    }
}
