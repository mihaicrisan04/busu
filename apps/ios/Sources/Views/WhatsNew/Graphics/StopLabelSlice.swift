import MapKit
import SwiftUI

/// Item 3 of 1.4: line 25 open on Memorandumului, drawn by the map's own
/// renderers, its selected trolleybus with the position's age, and the
/// tapped Memorandumului Sud showing its name and minutes. On the beat
/// 5m rolls to 4m.
struct StopLabelSlice: View {
    let beat: Bool

    /// Where the tapped stop sits on the canvas.
    private static let stopPoint = CGPoint(x: 296, y: 112)

    private var stop: PlainStopWithTime {
        WhatsNewSamples.memorandumuluiStop
    }

    private var stopCoordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: stop.stopLat, longitude: stop.stopLon)
    }

    var body: some View {
        WhatsNewMapStill(centring: stopCoordinate, at: Self.stopPoint) { map in
            if let map {
                Image(uiImage: map.drawing(ColoredPolyline.openLine(
                    WhatsNewSamples.memorandumuluiShape, color: UIColor(WhatsNewSamples.line25.color),
                    split: WhatsNewSamples.memorandumuluiSplit, zoom: RouteLineZoom(metersPerPoint: map.metersPerPoint)
                )))
                if let bus = WhatsNewSamples.memorandumuluiBus, let point = map.point(bus.coordinate) {
                    selectedBus(bus)
                        .position(x: point.x, y: point.y - VehicleMarker.size / 2)
                }
            }
            label
                .position(map?.point(stopCoordinate) ?? Self.stopPoint)
        }
    }

    /// The selected marker, which scales itself up, with its age badge on
    /// its top right corner, scaled with it as on the map.
    private func selectedBus(_ bus: Vehicle) -> some View {
        MapMarker { VehicleMarker(vehicle: bus, selected: true) }
            .overlay {
                Color.clear
                    .overlay(alignment: .topTrailing) {
                        PositionAgeLabel(seconds: WhatsNewSamples.positionAge, color: WhatsNewSamples.line25.color)
                            .fixedSize()
                            .offset(
                                x: PositionAgeBadge.size.width - PositionAgeBadge.overlap.width,
                                y: PositionAgeBadge.overlap.height - PositionAgeBadge.size.height
                            )
                    }
                    .scaleEffect(VehicleAnnotationView.selectedScale)
            }
    }

    /// The tapped stop's label, its circle on the stop and its name to the left, where there's room.
    private var label: some View {
        RouteStopLabel(
            name: stop.stopName, minutes: WhatsNewSamples.memorandumuluiMinutes(beat: beat),
            color: WhatsNewSamples.line25.color, flipped: true
        ) {}
            .fixedSize()
            .frame(width: 0, height: 0, alignment: .trailing)
            .offset(x: RouteStopLabel.circleInset)
    }
}
