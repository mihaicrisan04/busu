import MapKit
import SwiftUI

/// Item 3: A. Vlaicu open on the map, the 30 on its way, and the top of its
/// sheet over it. The 5 goes from 1 min to now on the beat.
struct StationSlice: View {
    let beat: Bool

    @Environment(\.colorScheme) private var colorScheme
    @State private var map: WhatsNewMapSnapshot.Shot?

    /// Where the open station sits on the canvas.
    private static let stationPoint = CGPoint(x: 215, y: 74)
    private static let sheet = CGRect(x: 12, y: 136, width: 352, height: 200)

    var body: some View {
        ZStack(alignment: .topLeading) {
            mapLayer
            sheetSlice
                .frame(width: Self.sheet.width, height: Self.sheet.height, alignment: .top)
                .background(Color(.systemGroupedBackground))
                .clipShape(.rect(cornerRadius: 30, style: .continuous))
                .shadow(color: .black.opacity(0.08), radius: 10, y: -2)
                .offset(x: Self.sheet.minX, y: Self.sheet.minY)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height, alignment: .topLeading)
        .clipped()
        .task(id: colorScheme) {
            map = await WhatsNewMapSnapshot.shot(
                centring: WhatsNewSamples.stationCoordinate, at: Self.stationPoint,
                size: WhatsNewGraphic.canvas, colorScheme: colorScheme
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
                if let vehicle = WhatsNewSamples.vehicle, let point = map.point(vehicle.coordinate) {
                    MapMarker { VehicleMarker(vehicle: vehicle) }
                        .position(x: point.x, y: point.y - VehicleMarker.size / 2)
                }
            }
            MapMarker { OpenStationMarker() }
                .position(map?.point(WhatsNewSamples.stationCoordinate) ?? Self.stationPoint)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height)
        .animation(.easeOut(duration: 0.25), value: map != nil)
    }

    private var sheetSlice: some View {
        VStack(spacing: 0) {
            SheetGrabber()
                .padding(.top, 6)
            HStack(spacing: DS.Space.s) {
                StationTitle(name: "A. Vlaicu", isFavorite: false, isOnLockScreen: false)
                Spacer(minLength: DS.Space.s)
                HeaderGlassButton(systemImage: "ellipsis") {}
                HeaderCloseButton {}
            }
            .frame(height: 57)
            .padding(.horizontal, DS.Space.l)
            VStack(spacing: 0) {
                ForEach(WhatsNewSamples.stationLines(beat: beat)) { line in
                    StationLineRow(line: line) { _ in }
                }
            }
            .padding(.horizontal, DS.Space.l)
        }
        .allowsHitTesting(false)
    }
}

/// The live map's own UIKit marker, drawn at its size.
private struct MapMarker<Marker: UIView>: UIViewRepresentable {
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

    func sizeThatFits(_: ProposedViewSize, uiView: UIView, context _: Context) -> CGSize? {
        uiView.bounds.size
    }
}

/// The station the sheet is about, as the map marks it once it's open.
private final class OpenStationMarker: StationAnnotationView {
    init() {
        super.init(annotation: nil, reuseIdentifier: nil)
        configure(color: .secondaryLabel)
        setActive(true, animated: false)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }
}

/// A bus as the map draws it, in the minimal style.
private final class VehicleMarker: VehicleAnnotationView {
    static let size: CGFloat = 36

    init(vehicle: Vehicle) {
        super.init(annotation: nil, reuseIdentifier: nil)
        configure(vehicle: vehicle, style: .minimal, offDirection: false)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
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

    private static var cache: [ColorScheme: Shot] = [:]

    /// The map with `coordinate` at `point` of an image of `size`; nil offline.
    static func shot(
        centring coordinate: CLLocationCoordinate2D, at point: CGPoint, size: CGSize, colorScheme: ColorScheme
    ) async -> Shot? {
        if let cached = cache[colorScheme] {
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
        cache[colorScheme] = shot
        return shot
    }
}
