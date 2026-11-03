import ActivityKit
import SwiftUI
import WidgetKit

/// A followed bus on the lock screen and in the Dynamic Island: the line, where
/// it's headed and the minutes until it reaches the station.
struct FollowLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FollowAttributes.self) { context in
            HStack(spacing: 12) {
                FollowLine(attributes: context.attributes, size: 40)
                VStack(alignment: .leading, spacing: 2) {
                    Text(verbatim: context.attributes.headsign)
                        .font(.system(size: 17, weight: .bold, design: .rounded))
                        .lineLimit(1)
                    if context.isStale {
                        LiveActivityUpdatedAt(updatedAt: context.state.updatedAt)
                    }
                }
                Spacer(minLength: 8)
                FollowMinutes(context: context)
                    .font(.system(size: 24, weight: .heavy, design: .rounded))
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    FollowLine(attributes: context.attributes, size: 34)
                        .padding(.leading, 4)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    FollowMinutes(context: context)
                        .font(.system(size: 22, weight: .heavy, design: .rounded))
                        .padding(.trailing, 4)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Text(verbatim: context.attributes.headsign)
                        .font(.system(size: 17, weight: .bold, design: .rounded))
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 4)
                }
            } compactLeading: {
                FollowLine(attributes: context.attributes, size: 16)
            } compactTrailing: {
                FollowMinutes(context: context)
                    .font(.system(size: 14, weight: .heavy, design: .rounded))
                    .frame(maxWidth: 64)
            } minimal: {
                FollowLine(attributes: context.attributes, size: 15)
            }
        }
    }
}

private struct FollowLine: View {
    let attributes: FollowAttributes
    let size: CGFloat

    var body: some View {
        Text(verbatim: attributes.line)
            .font(.system(size: size, weight: .heavy, design: .rounded))
            .foregroundStyle(Color(TransitPalette.color(
                .forLine(routeType: attributes.routeType, shortName: attributes.line), tone: attributes.tone
            )))
            .lineLimit(1)
            .minimumScaleFactor(0.6)
    }
}

/// The system counts the minutes down from the arrival on its own, so they stay
/// right while the app is suspended. Stale (`staleDate`) means either the bus
/// is due, so it reads "now", or no update came for a while, so it shows the
/// estimated clock time instead of a countdown nobody vouches for.
private struct FollowMinutes: View {
    let context: ActivityViewContext<FollowAttributes>

    var body: some View {
        let state = context.state
        Group {
            if state.atStation || (context.isStale && state.dueDate <= Date()) {
                Text("now")
            } else if context.isStale {
                Text(verbatim: "~\(StationCountdown.clock(state.arrival))")
            } else {
                Text(.currentDate, format: SystemFormatStyle.DateOffset(
                    to: state.arrival.addingTimeInterval(30),
                    allowedFields: [.minute],
                    maxFieldCount: 1,
                    sign: .never
                ))
            }
        }
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.6)
        .contentTransition(.numericText())
    }
}

/// "Updated at 22:51", under a stale activity.
struct LiveActivityUpdatedAt: View {
    let updatedAt: Double

    var body: some View {
        Text("Updated at \(StationCountdown.clock(Date(timeIntervalSince1970: updatedAt)))")
            .font(.system(size: 12, weight: .bold, design: .rounded))
            .foregroundStyle(.secondary)
            .lineLimit(1)
    }
}
