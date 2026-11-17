import SwiftUI

/// A starred station on the Schedules board: its name, then its next buses on
/// one line (`BusStrip`), starred lines first. Tapping it opens the station
/// sheet. The board keeps the station subscribed (`LiveStationsFeed`).
struct FavoriteStationRow: View {
    let station: FavoriteStation
    @ObservedObject var model: StopArrivalsModel
    let action: () -> Void

    @EnvironmentObject private var favorites: FavoritesManager

    var body: some View {
        Button(action: action) {
            // times are worked out from the clock, so they tick too
            TimelineView(StationLine.clock) { context in
                VStack(alignment: .leading, spacing: DS.Space.xs) {
                    Text(station.name)
                        .font(.title3.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)
                    BusStrip(
                        lines: model.lines(at: context.date, starred: favorites.favoriteIds),
                        isLoading: !model.hasLoaded,
                        size: 22
                    )
                }
            }
            .padding(.horizontal)
            .padding(.vertical, DS.Space.l)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.primary.opacity(0.05))
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
    }
}
