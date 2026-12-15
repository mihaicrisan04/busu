import MapKit
import SwiftUI

/// A still of the map filling the canvas, `point` at `coordinate`, with
/// `markers` drawn over it once it's there (nil until then, or offline).
struct WhatsNewMapStill<Markers: View>: View {
    let coordinate: CLLocationCoordinate2D
    let point: CGPoint
    var showsTraffic = false
    @ViewBuilder let markers: (WhatsNewMapSnapshot.Shot?) -> Markers

    @Environment(\.colorScheme) private var colorScheme
    @State private var map: WhatsNewMapSnapshot.Shot?

    init(
        centring coordinate: CLLocationCoordinate2D, at point: CGPoint, showsTraffic: Bool = false,
        @ViewBuilder markers: @escaping (WhatsNewMapSnapshot.Shot?) -> Markers
    ) {
        self.coordinate = coordinate
        self.point = point
        self.showsTraffic = showsTraffic
        self.markers = markers
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            Color.cardInterior
            if let map {
                Image(uiImage: map.image)
                    .resizable()
                    .id(map.image)
                    .transition(.opacity)
            }
            markers(map)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height)
        .clipped()
        .animation(.easeOut(duration: 0.25), value: map?.image)
        .task(id: Look(colorScheme: colorScheme, showsTraffic: showsTraffic)) {
            map = await WhatsNewMapSnapshot.shot(
                centring: coordinate, at: point, size: WhatsNewGraphic.canvas, colorScheme: colorScheme,
                showsTraffic: showsTraffic
            )
        }
    }

    private struct Look: Equatable {
        let colorScheme: ColorScheme
        let showsTraffic: Bool
    }
}

/// A still of the map around a point, drawn once per appearance and kept for
/// the session: no live MapKit inside the sheet.
@MainActor
enum WhatsNewMapSnapshot {
    struct Shot {
        let image: UIImage
        let point: (CLLocationCoordinate2D) -> CGPoint?
        /// The still's scale, which sets how the live map would draw the open line on it.
        let metersPerPoint: Double
    }

    private struct Key: Hashable {
        let latitude: Double
        let longitude: Double
        let pointX: CGFloat
        let pointY: CGFloat
        let colorScheme: ColorScheme
        let showsTraffic: Bool
    }

    private static var cache: [Key: Shot] = [:]

    /// The map with `coordinate` at `point` of an image of `size`; nil offline.
    static func shot(
        centring coordinate: CLLocationCoordinate2D, at point: CGPoint, size: CGSize, colorScheme: ColorScheme,
        showsTraffic: Bool = false
    ) async -> Shot? {
        let key = Key(
            latitude: coordinate.latitude, longitude: coordinate.longitude, pointX: point.x, pointY: point.y,
            colorScheme: colorScheme, showsTraffic: showsTraffic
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
        configuration.showsTraffic = showsTraffic
        options.preferredConfiguration = configuration
        guard let snapshot = try? await MKMapSnapshotter(options: options).start() else { return nil }
        let east = MKMapPoint(centre)
        let reach = 1000.0
        let across = snapshot.point(for: MKMapPoint(x: east.x + reach, y: east.y).coordinate).x - snapshot.point(for: centre).x
        let shot = Shot(
            image: snapshot.image, point: { snapshot.point(for: $0) },
            metersPerPoint: MKMetersPerMapPointAtLatitude(centre.latitude) * reach / across
        )
        cache[key] = shot
        return shot
    }
}

extension WhatsNewMapSnapshot.Shot {
    /// `lines` as the live map's own renderers draw them over this still, on
    /// a clear image of its size.
    func drawing(_ lines: [ColoredPolyline]) -> UIImage {
        UIGraphicsImageRenderer(size: image.size).image { context in
            for line in lines {
                draw(line, in: context.cgContext)
            }
        }
    }

    /// A renderer draws in map points from its overlay's corner; the still
    /// is the same Mercator map, scaled.
    private func draw(_ line: ColoredPolyline, in context: CGContext) {
        let corner = line.boundingMapRect.origin
        let reach = 10000.0
        let far = MKMapPoint(x: corner.x + reach, y: corner.y + reach)
        guard let origin = point(corner.coordinate), let end = point(far.coordinate) else { return }
        let zoomScale = (end.x - origin.x) / reach
        let renderer = line.makeRenderer()
        context.saveGState()
        context.setAlpha(renderer.alpha)
        context.translateBy(x: origin.x, y: origin.y)
        context.scaleBy(x: zoomScale, y: zoomScale)
        renderer.draw(line.boundingMapRect, zoomScale: zoomScale, in: context)
        context.restoreGState()
    }
}

/// The live map's own UIKit marker, drawn at its size.
struct MapMarker<Marker: UIView>: UIViewRepresentable {
    let make: () -> Marker

    init(_ make: @escaping () -> Marker) {
        self.make = make
    }

    func makeUIView(context _: Context) -> UIView {
        let marker = make()
        let host = UIView(frame: CGRect(origin: .zero, size: marker.bounds.size))
        marker.center = CGPoint(x: host.bounds.midX, y: host.bounds.midY)
        host.addSubview(marker)
        return host
    }

    func updateUIView(_: UIView, context _: Context) {}

    /// The marker's own size: the host's bounds are whatever SwiftUI last gave it.
    func sizeThatFits(_: ProposedViewSize, uiView: UIView, context _: Context) -> CGSize? {
        uiView.subviews.first?.bounds.size
    }
}

/// A bus as the map draws it, in the minimal style; `selected` as the open line's bus.
final class VehicleMarker: VehicleAnnotationView {
    static let size: CGFloat = 36

    init(vehicle: Vehicle, selected: Bool = false) {
        super.init(annotation: nil, reuseIdentifier: nil)
        configure(vehicle: vehicle, style: .minimal, offDirection: false)
        if selected {
            setSelected(true, routeColor: nil, animated: false)
        }
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }
}
