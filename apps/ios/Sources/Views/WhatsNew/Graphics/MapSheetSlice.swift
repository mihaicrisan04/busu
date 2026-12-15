import MapKit
import SwiftUI

/// A map sheet's top over a still of the map, as the map screen shows one:
/// the map drawn with `point` at `coordinate`, the sheet's top at `sheet`,
/// its bottom cut by the canvas.
struct MapSheetSlice<Markers: View, Content: View>: View {
    let coordinate: CLLocationCoordinate2D
    let point: CGPoint
    let sheet: CGRect
    var showsTraffic = false
    @ViewBuilder let markers: (WhatsNewMapSnapshot.Shot?) -> Markers
    @ViewBuilder let content: () -> Content

    init(
        centring coordinate: CLLocationCoordinate2D, at point: CGPoint, sheet: CGRect, showsTraffic: Bool = false,
        @ViewBuilder markers: @escaping (WhatsNewMapSnapshot.Shot?) -> Markers = { _ in EmptyView() },
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.coordinate = coordinate
        self.point = point
        self.sheet = sheet
        self.showsTraffic = showsTraffic
        self.markers = markers
        self.content = content
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            WhatsNewMapStill(centring: coordinate, at: point, showsTraffic: showsTraffic, markers: markers)
            content()
                .frame(width: sheet.width, height: sheet.height, alignment: .top)
                .background(Color(.systemGroupedBackground))
                .clipShape(.rect(cornerRadius: WhatsNewGraphic.sheetRadius, style: .continuous))
                .shadow(color: .black.opacity(0.08), radius: 10, y: -2)
                .offset(x: sheet.minX, y: sheet.minY)
                .allowsHitTesting(false)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height, alignment: .topLeading)
        .clipped()
    }
}
