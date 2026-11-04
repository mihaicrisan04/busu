import SwiftUI

/// A station's lines as a departure board, for a phone turned sideways: the
/// station and the clock on top, then one row per line+direction with minutes
/// to the next bus, or the scheduled clock time ("~22:58" unless it's the
/// published departure) when none is out. Always dark,
/// big rounded type, nothing else.
struct StationBoard: View {
    let title: String
    @ObservedObject var model: StopArrivalsModel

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
                // scheduled rows count down from the clock, so they tick too
                TimelineView(.everyMinute) { _ in
                    VStack(spacing: DS.Space.l) {
                        ForEach(model.lines) { line in
                            StationBoardRow(line: line)
                        }
                    }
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
        .animation(reduceMotion ? nil : DS.Motion.snappy, value: model.lines)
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

    @ViewBuilder
    private var when: some View {
        if let arrival = line.arrival {
            Text(arrival.etaMinutes <= 0 ? String(localized: "now") : "\(arrival.etaMinutes)′")
                .fontWeight(.heavy)
                .rollingMinutes(arrival.etaMinutes)
        } else if let pass = line.scheduled {
            TimeText(pass.time, approximate: !pass.exact)
                .monospacedDigit()
                .foregroundStyle(.secondary)
        }
    }

    /// The board is always dark but keeps the light theme's purple.
    private var lightPurple: Color {
        Color(UIColor.forLine(routeType: line.routeType, shortName: line.routeShortName).resolvedColor(with: UITraitCollection(userInterfaceStyle: .light)))
    }
}
