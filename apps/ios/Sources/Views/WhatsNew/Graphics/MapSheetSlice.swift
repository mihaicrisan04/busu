import MapKit
import SwiftUI

/// A map sheet's top over a still of the map, as the map screen shows one:
/// the map drawn with `point` at `coordinate`, the sheet's top at `sheet`,
/// its bottom cut by the canvas. Items 3 and 4.
struct MapSheetSlice<Markers: View, Content: View>: View {
    let coordinate: CLLocationCoordinate2D
    let point: CGPoint
    let sheet: CGRect
    /// Drawn over the map once it's there (nil until then, or offline).
    @ViewBuilder let markers: (WhatsNewMapSnapshot.Shot?) -> Markers
    @ViewBuilder let content: () -> Content

    @Environment(\.colorScheme) private var colorScheme
    @State private var map: WhatsNewMapSnapshot.Shot?

    init(
        centring coordinate: CLLocationCoordinate2D, at point: CGPoint, sheet: CGRect,
        @ViewBuilder markers: @escaping (WhatsNewMapSnapshot.Shot?) -> Markers = { _ in EmptyView() },
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.coordinate = coordinate
        self.point = point
        self.sheet = sheet
        self.markers = markers
        self.content = content
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            mapLayer
            content()
                .frame(width: sheet.width, height: sheet.height, alignment: .top)
                .background(Color(.systemGroupedBackground))
                .clipShape(.rect(cornerRadius: 30, style: .continuous))
                .shadow(color: .black.opacity(0.08), radius: 10, y: -2)
                .offset(x: sheet.minX, y: sheet.minY)
                .allowsHitTesting(false)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height, alignment: .topLeading)
        .clipped()
        .task(id: colorScheme) {
            map = await WhatsNewMapSnapshot.shot(
                centring: coordinate, at: point, size: WhatsNewGraphic.canvas, colorScheme: colorScheme
            )
        }
    }

    private var mapLayer: some View {
        ZStack(alignment: .topLeading) {
            Color.cardInterior
            if let map {
                Image(uiImage: map.image)
                    .resizable()
                    .transition(.opacity)
            }
            markers(map)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height)
        .animation(.easeOut(duration: 0.25), value: map != nil)
    }
}

/// A still of the map around a point, drawn once per appearance and kept for
/// the session: no live MapKit inside the sheet.
@MainActor
enum WhatsNewMapSnapshot {
    struct Shot {
        let image: UIImage
        let point: (CLLocationCoordinate2D) -> CGPoint?
    }

    private struct Key: Hashable {
        let latitude: Double
        let longitude: Double
        let pointX: CGFloat
        let pointY: CGFloat
        let colorScheme: ColorScheme
    }

    private static var cache: [Key: Shot] = [:]

    /// The map with `coordinate` at `point` of an image of `size`; nil offline.
    static func shot(
        centring coordinate: CLLocationCoordinate2D, at point: CGPoint, size: CGSize, colorScheme: ColorScheme
    ) async -> Shot? {
        let key = Key(
            latitude: coordinate.latitude, longitude: coordinate.longitude, pointX: point.x, pointY: point.y,
            colorScheme: colorScheme
        )
        if let cached = cache[key] {
            return cached
        }
        let span = MKCoordinateSpan(latitudeDelta: 0.0042, longitudeDelta: 0.0042 * size.width / size.height * 1.45)
        // shift the centre so the station lands on `point`, not mid-image
        let latPerPoint = span.latitudeDelta / size.height
        let lonPerPoint = span.longitudeDelta / size.width
        let centre = CLLocationCoordinate2D(
            latitude: coordinate.latitude + (point.y - size.height / 2) * latPerPoint,
            longitude: coordinate.longitude - (point.x - size.width / 2) * lonPerPoint
        )
        let options = MKMapSnapshotter.Options()
        options.region = MKCoordinateRegion(center: centre, span: span)
        options.size = size
        options.traitCollection = UITraitCollection(userInterfaceStyle: colorScheme == .dark ? .dark : .light)
        let configuration = MKStandardMapConfiguration()
        configuration.pointOfInterestFilter = .excludingAll
        options.preferredConfiguration = configuration
        guard let snapshot = try? await MKMapSnapshotter(options: options).start() else { return nil }
        let shot = Shot(image: snapshot.image) { snapshot.point(for: $0) }
        cache[key] = shot
        return shot
    }
}
