import CoreLocation
import SwiftUI

/// Item 1 of 1.4: line 25's sheet over the map, its stops with one of its
/// trolleybuses on the rail past the folded stops, minutes beside the stops
/// ahead. On the beat it rides onto Calea Mănăștur and every minute rolls
/// down by one.
struct StopsTimelineSlice: View {
    let beat: Bool

    /// The map behind: around Calea Mănăștur, where the bus is headed.
    private var mapCoordinate: CLLocationCoordinate2D {
        let stop = WhatsNewSamples.line25Stops[WhatsNewSamples.line25NextStop]
        return CLLocationCoordinate2D(latitude: stop.stopLat, longitude: stop.stopLon)
    }

    var body: some View {
        MapSheetSlice(
            centring: mapCoordinate, at: CGPoint(x: 188, y: 8),
            sheet: CGRect(x: 12, y: 16, width: 352, height: 320)
        ) {
            VStack(spacing: 0) {
                SheetGrabber()
                    .padding(.top, 6)
                StopsTimeline(
                    color: WhatsNewSamples.line25.color,
                    routeId: WhatsNewSamples.line25.routeId,
                    stops: WhatsNewSamples.line25Stops,
                    vehicle: WhatsNewSamples.line25Bus(beat: beat),
                    stopMinutes: WhatsNewSamples.line25StopMinutes(beat: beat),
                    stopRoutes: [:],
                    onSelectRoute: { _ in },
                    onSelectStop: { _ in }
                )
                .padding(.horizontal)
                .padding(.top, DS.Space.m)
            }
        }
    }
}
