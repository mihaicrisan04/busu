import SwiftUI

/// A starred station on the Schedules board, laid out like the line rows
/// around it: the station, the soonest bus through it, and its countdown, in
/// the line colour when live and grey when only scheduled, with a "~" when it's
/// only roughly then. Tapping it opens the station sheet. The board keeps the
/// station subscribed (`FavoriteStationsFeed`).
struct FavoriteStationRow: View {
    let station: FavoriteStation
    @ObservedObject var model: StopArrivalsModel
    let action: () -> Void

    @EnvironmentObject private var repository: TransitDataRepository

    var body: some View {
        Button(action: action) {
            // countdowns are worked out from the clock, so they tick too
            TimelineView(StationLine.clock) { context in
                let next = model.lines(at: context.date).first
                HStack(alignment: .center, spacing: DS.Space.m) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(station.name)
                            .font(.title3.weight(.bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.85)
                        // the bus line's height in every state, so loading,
                        // empty and live rows are all the same size
                        ZStack(alignment: .leading) {
                            LineNumber(shortName: "0", color: .clear, size: 17).hidden()
                            bus(next)
                        }
                    }
                    Spacer(minLength: DS.Space.s)
                    ZStack(alignment: .trailing) {
                        BoardCountdown(minutes: 10, color: .clear).hidden()
                        if let next {
                            BoardCountdown(
                                minutes: next.minutesAway,
                                color: next.arrival == nil ? .secondary : next.color,
                                approximate: next.when.isApproximate
                            )
                        } else if !model.hasLoaded, !repository.isOffline {
                            SkeletonBlock(cornerRadius: 8).frame(width: 36, height: 34)
                        }
                    }
                }
                .animation(DS.Motion.snappy, value: next?.tripId)
            }
            .padding(.horizontal)
            .padding(.vertical, DS.Space.l)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.primary.opacity(0.05))
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .animation(Skeleton.crossfade, value: model.hasLoaded)
    }

    @ViewBuilder
    private func bus(_ line: StationLine?) -> some View {
        if let line {
            HStack(spacing: DS.Space.s) {
                LineNumber(shortName: line.routeShortName, color: line.color, size: 17)
                Text(line.headsign)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
        } else if repository.isOffline {
            note("Can’t reach the server")
        } else if !model.hasLoaded {
            SkeletonText(font: .subheadline, height: 10, width: 120)
        } else {
            note("No buses approaching right now")
        }
    }

    private func note(_ text: LocalizedStringKey) -> some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .lineLimit(1)
    }
}
