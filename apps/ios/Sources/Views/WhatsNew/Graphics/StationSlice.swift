import MapKit
import SwiftUI

/// Item 3: A. Vlaicu open on the map, the 30 on its way, and the top of its
/// sheet over it. The 5 goes from 1 min to now on the beat.
struct StationSlice: View {
    let beat: Bool

    /// Where the open station sits on the canvas.
    private static let stationPoint = CGPoint(x: 215, y: 74)

    var body: some View {
        MapSheetSlice(
            centring: WhatsNewSamples.stationCoordinate, at: Self.stationPoint,
            sheet: CGRect(x: 12, y: 136, width: 352, height: 200)
        ) { map in
            if let map, let vehicle = WhatsNewSamples.vehicle, let point = map.point(vehicle.coordinate) {
                MapMarker { VehicleMarker(vehicle: vehicle) }
                    .position(x: point.x, y: point.y - VehicleMarker.size / 2)
            }
            MapMarker { OpenStationMarker() }
                .position(map?.point(WhatsNewSamples.stationCoordinate) ?? Self.stationPoint)
        } content: {
            sheetSlice
        }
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
