import SwiftUI

// The Live Activities' content, apart from ActivityKit's context so the app's
// state gallery can draw every state too.

/// A followed bus on the lock screen: line, where it's headed, minutes.
struct FollowLockScreen: View {
    let attributes: FollowAttributes
    let state: FollowAttributes.ContentState
    let isStale: Bool
    /// Fixed minutes in place of the system's countdown, for graphics that
    /// must hold still.
    var when: StationCountdown.When?

    var body: some View {
        HStack(spacing: 12) {
            LineNumberText(following: attributes, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: attributes.headsign)
                    .font(.system(size: 17, weight: .bold, design: .rounded))
                    .lineLimit(1)
                if isStale {
                    UpdatedAtText(date: state.updatedAt.date)
                }
            }
            Spacer(minLength: 8)
            Group {
                if let when {
                    WhenText(when: when)
                } else {
                    FollowMinutes(state: state, isStale: isStale)
                }
            }
            .font(.system(size: 24, weight: .heavy, design: .rounded))
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 16)
    }
}

extension LineNumberText {
    init(following attributes: FollowAttributes, size: CGFloat) {
        self.init(line: attributes.line, routeType: attributes.routeType, tone: attributes.tone, size: size)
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

/// A watched station: the station board, saying when it was last updated once stale.
struct StationWatchBoard: View {
    let attributes: StationWatchAttributes
    let state: StationWatchAttributes.ContentState
    let isStale: Bool
    var numberSize: CGFloat = 28
    var timeSize: CGFloat = 15

    var body: some View {
        StationColumnsBoard(
            name: attributes.stopName,
            rows: state.board(at: .now, isStale: isStale),
            updatedAt: isStale ? state.updatedAt.date : nil,
            tone: attributes.tone,
            numberSize: numberSize,
            timeSize: timeSize
        )
    }
}

/// A Live Activity that ended when Busu+ did: the bus or station in the corner,
/// the sad lock, one line. A tap opens Busu+ on the activity's own page.
struct LockedActivity: View {
    let title: String

    var body: some View {
        LockedBoard(title: title, message: .liveLocked, size: .activity)
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
    }

    /// Busu+ on `page`: Lock Screen for a followed bus, Live Activities for a watched station.
    static func url(_ page: PlusLink.Page) -> URL {
        PlusLink.url(page: page, trigger: .liveActivity)
    }
}

extension FollowAttributes {
    /// "25 · Bucium"
    var lockedTitle: String {
        "\(line) · \(headsign)"
    }
}
