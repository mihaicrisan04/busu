import SwiftUI

extension View {
    /// A station's arrivals sheet away from the map (Favorites, Search). A
    /// tapped bus closes the sheet first and is handed on once it has gone, so
    /// whatever comes next doesn't fight the dismissal.
    func stationSheet(
        _ station: Binding<PlainStop?>,
        from origin: AnalyticsEvent.StopViewOrigin,
        onSelectArrival: @escaping (StopArrival) -> Void
    ) -> some View {
        modifier(StationSheetHost(station: station, origin: origin, onSelectArrival: onSelectArrival))
    }
}

private struct StationSheetHost: ViewModifier {
    @Binding var station: PlainStop?
    let origin: AnalyticsEvent.StopViewOrigin
    let onSelectArrival: (StopArrival) -> Void

    @State private var pendingArrival: StopArrival?

    func body(content: Content) -> some View {
        content
            .sheet(item: $station, onDismiss: handOver) { station in
                StationArrivalsSheet(
                    station: station,
                    origin: origin,
                    onSelect: { arrival in
                        pendingArrival = arrival
                        self.station = nil
                    },
                    onClose: { self.station = nil }
                )
            }
            .sensoryFeedback(.selection, trigger: station?.stopId)
    }

    private func handOver() {
        guard let arrival = pendingArrival else { return }
        pendingArrival = nil
        onSelectArrival(arrival)
    }
}

extension PlainStop {
    /// A starred station's stop: the loaded one, or one made from what the
    /// favourite kept when the stop list hasn't loaded.
    init(favorite: FavoriteStation, in stops: [PlainStop]) {
        if let stop = stops.first(where: { $0.stopId == favorite.stopId }) {
            self = stop
        } else {
            self.init(
                _id: "",
                stopId: favorite.stopId,
                stopName: favorite.name,
                stopDesc: nil,
                stopLat: 0,
                stopLon: 0,
                locationType: nil,
                stopCode: nil
            )
        }
    }
}
