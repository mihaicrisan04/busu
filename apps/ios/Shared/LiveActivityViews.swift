import SwiftUI

// The Live Activities' content, apart from ActivityKit's context so the app's
// state gallery can draw every state too.

/// A followed bus on the lock screen: line, where it's headed, minutes.
struct FollowLockScreen: View {
    let attributes: FollowAttributes
    let state: FollowAttributes.ContentState
    let isStale: Bool

    var body: some View {
        HStack(spacing: 12) {
            FollowLine(attributes: attributes, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: attributes.headsign)
                    .font(.system(size: 17, weight: .bold, design: .rounded))
                    .lineLimit(1)
                if isStale {
                    LiveActivityUpdatedAt(updatedAt: state.updatedAt)
                }
            }
            Spacer(minLength: 8)
            FollowMinutes(state: state, isStale: isStale)
                .font(.system(size: 24, weight: .heavy, design: .rounded))
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 16)
    }
}

struct FollowLine: View {
    let attributes: FollowAttributes
    let size: CGFloat

    var body: some View {
        Text(verbatim: attributes.line)
            .font(.system(size: size, weight: .heavy, design: .rounded))
            .foregroundStyle(Color(TransitPalette.color(forRouteType: attributes.routeType, tone: attributes.tone)))
            .lineLimit(1)
            .minimumScaleFactor(0.6)
    }
}

/// The system counts the minutes down from the arrival on its own, so they stay
/// right while the app is suspended, and stops at zero. Stale (`staleDate`)
/// means either the bus is due, so it reads "now", or no update came for a
/// while, so it shows the estimated clock time instead.
struct FollowMinutes: View {
    let state: FollowAttributes.ContentState
    let isStale: Bool

    var body: some View {
        WhenText(when: state.when(at: .now, isStale: isStale))
    }
}

/// "Updated at 22:51", on a stale activity.
struct LiveActivityUpdatedAt: View {
    let updatedAt: Double

    var body: some View {
        Text("Updated at \(StationCountdown.clock(Date(timeIntervalSince1970: updatedAt)))")
            .font(.system(size: 12, weight: .bold, design: .rounded))
            .foregroundStyle(.secondary)
            .lineLimit(1)
    }
}

/// A watched station: its name, then its next three lines in columns.
struct StationWatchBoard: View {
    let attributes: StationWatchAttributes
    let state: StationWatchAttributes.ContentState
    let isStale: Bool
    var numberSize: CGFloat = 28
    var timeSize: CGFloat = 15

    var body: some View {
        VStack(alignment: .leading, spacing: numberSize / 3) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(verbatim: attributes.stopName)
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .lineLimit(1)
                Spacer(minLength: 4)
                if isStale {
                    LiveActivityUpdatedAt(updatedAt: state.updatedAt)
                }
            }
            let rows = state.board(at: .now, isStale: isStale)
            HStack(alignment: .bottom, spacing: 12) {
                if rows.isEmpty {
                    Text(verbatim: "—")
                        .font(.system(size: numberSize, weight: .heavy, design: .rounded))
                        .foregroundStyle(.secondary)
                }
                ForEach(rows, id: \.line) { row in
                    VStack(alignment: .leading, spacing: 2) {
                        StationWatchLine(row: row, tone: attributes.tone, size: numberSize)
                        StationWatchTime(row: row, tone: attributes.tone)
                            .font(.system(size: timeSize, weight: .bold, design: .rounded))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
        }
    }
}

struct StationWatchLine: View {
    let row: StationCountdown.Row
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

/// A row's time, with a live mark while it counts down.
struct StationWatchTime: View {
    let row: StationCountdown.Row
    let tone: BrandTone

    var body: some View {
        HStack(spacing: 3) {
            WhenText(when: row.when)
            if row.when.isLive {
                LiveMark(routeType: row.routeType, tone: tone)
            }
        }
    }
}

/// The small radio-waves glyph after a live minute, in the line's colour.
struct LiveMark: View {
    let routeType: Int
    var tone: BrandTone = .purple

    var body: some View {
        Image(systemName: "dot.radiowaves.up.forward")
            .font(.system(size: 10, weight: .heavy))
            .foregroundStyle(Color(TransitPalette.color(forRouteType: routeType, tone: tone)))
            .accessibilityLabel("Live")
    }
}
