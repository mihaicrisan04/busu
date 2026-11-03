import ActivityKit
import SwiftUI
import WidgetKit

/// A watched station on the lock screen and in the Dynamic Island: its next
/// three lines, live minutes counting down on their own, timetable passes as
/// clock times. Once stale it says when it was last updated and shows clock
/// times only.
struct StationWatchLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: StationWatchAttributes.self) { context in
            VStack(alignment: .leading, spacing: 10) {
                StationWatchHeader(context: context)
                StationWatchColumns(context: context, numberSize: 28, timeSize: 15)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
            .widgetURL(StationLink.url(stopId: context.attributes.stopId))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 8) {
                        StationWatchHeader(context: context)
                        StationWatchColumns(context: context, numberSize: 24, timeSize: 14)
                    }
                    .padding(.horizontal, 4)
                }
            } compactLeading: {
                if let row = context.state.rows.first {
                    StationWatchLine(row: row, tone: context.attributes.tone, size: 16)
                }
            } compactTrailing: {
                if let row = context.state.rows.first {
                    StationWatchTime(row: row, tone: context.attributes.tone, isStale: context.isStale)
                        .font(.system(size: 14, weight: .heavy, design: .rounded))
                        .frame(maxWidth: 64)
                }
            } minimal: {
                if let row = context.state.rows.first {
                    StationWatchLine(row: row, tone: context.attributes.tone, size: 15)
                } else {
                    Image(systemName: "bus.fill")
                }
            }
            .widgetURL(StationLink.url(stopId: context.attributes.stopId))
        }
    }
}

private struct StationWatchHeader: View {
    let context: ActivityViewContext<StationWatchAttributes>

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 6) {
            Text(verbatim: context.attributes.stopName)
                .font(.system(size: 15, weight: .heavy, design: .rounded))
                .lineLimit(1)
            Spacer(minLength: 4)
            if context.isStale {
                LiveActivityUpdatedAt(updatedAt: context.state.updatedAt)
            }
        }
    }
}

private struct StationWatchColumns: View {
    let context: ActivityViewContext<StationWatchAttributes>
    let numberSize: CGFloat
    let timeSize: CGFloat

    var body: some View {
        HStack(alignment: .bottom, spacing: 12) {
            if context.state.rows.isEmpty {
                Text(verbatim: "—")
                    .font(.system(size: numberSize, weight: .heavy, design: .rounded))
                    .foregroundStyle(.secondary)
            }
            ForEach(context.state.rows, id: \.line) { row in
                VStack(alignment: .leading, spacing: 2) {
                    StationWatchLine(row: row, tone: context.attributes.tone, size: numberSize)
                    StationWatchTime(row: row, tone: context.attributes.tone, isStale: context.isStale)
                        .font(.system(size: timeSize, weight: .bold, design: .rounded))
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }
}

private struct StationWatchLine: View {
    let row: StationWatchAttributes.ContentState.Row
    let tone: BrandTone
    let size: CGFloat

    var body: some View {
        Text(verbatim: row.line)
            .font(.system(size: size, weight: .heavy, design: .rounded))
            .foregroundStyle(Color(TransitPalette.color(forRouteType: row.routeType, tone: tone)))
            .lineLimit(1)
            .minimumScaleFactor(0.6)
    }
}

/// A live bus counts down with a live mark while fresh and reads "~22:58" once
/// stale; a timetable pass is always its clock time, in grey.
private struct StationWatchTime: View {
    let row: StationWatchAttributes.ContentState.Row
    let tone: BrandTone
    let isStale: Bool

    var body: some View {
        Group {
            if !row.live {
                Text(verbatim: StationCountdown.clock(row.arrival))
                    .foregroundStyle(.secondary)
            } else if isStale {
                Text(verbatim: "~\(StationCountdown.clock(row.arrival))")
            } else {
                HStack(spacing: 3) {
                    Text(.currentDate, format: SystemFormatStyle.DateOffset(
                        to: row.arrival.addingTimeInterval(30),
                        allowedFields: [.minute],
                        maxFieldCount: 1,
                        sign: .never
                    ))
                    .contentTransition(.numericText())
                    Image(systemName: "dot.radiowaves.up.forward")
                        .font(.system(size: 10, weight: .heavy))
                        .foregroundStyle(Color(TransitPalette.color(forRouteType: row.routeType, tone: tone)))
                        .accessibilityLabel("Live")
                }
            }
        }
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.6)
    }
}
