#if DEBUG

    import MapKit
    import SwiftUI

    /// The map's live zoom, published for the debug scale overlay.
    @MainActor @Observable
    final class MapScaleProbe {
        static let shared = MapScaleProbe()

        @ObservationIgnored private(set) weak var map: MKMapView?
        private(set) var metersPerPoint: Double = 0
        private(set) var widthMeters: Double = 0

        func track(_ map: MKMapView) {
            let width = Double(map.bounds.width)
            let rect = map.visibleMapRect
            guard width > 0, rect.size.width > 0 else { return }
            self.map = map
            metersPerPoint = VehicleClusterEngine.metersPerPoint(in: rect, zoomScale: width / rect.size.width)
            widthMeters = metersPerPoint * width
        }
    }

    /// Apple's scale bar over a readout of the zoom the cluster engine sees:
    /// metres per point, metres across the screen, and whether buses cluster.
    struct MapScaleOverlay: View {
        private let probe = MapScaleProbe.shared
        private let overrides = DebugOverrides.shared

        var body: some View {
            if overrides.showsMapScale, probe.metersPerPoint > 0, let map = probe.map {
                VStack(alignment: .leading, spacing: DS.Space.xs) {
                    ScaleBar(map: map)
                        .frame(width: 140, height: 20)
                    Text(verbatim: readout)
                        .font(.caption.weight(.semibold).monospacedDigit())
                        .contentTransition(.numericText())
                        .animation(.snappy, value: readout)
                        .padding(.horizontal, DS.Space.s + 2)
                        .padding(.vertical, DS.Space.xs + 1)
                        .modifier(GlassCapsule())
                }
                .allowsHitTesting(false)
                .accessibilityHidden(true)
            }
        }

        private var readout: String {
            let perPoint = probe.metersPerPoint.formatted(.number.precision(.fractionLength(2)))
            let across = Int((probe.widthMeters / 10).rounded() * 10)
            let mode = VehicleClusterEngine.current.isSolo(atMetersPerPoint: probe.metersPerPoint) ? "solo" : "clusters"
            return "\(perPoint) m/pt · \(across) m wide · \(mode)"
        }
    }

    private struct ScaleBar: UIViewRepresentable {
        let map: MKMapView

        func makeUIView(context _: Context) -> MKScaleView {
            let scale = MKScaleView(mapView: map)
            scale.scaleVisibility = .visible
            scale.legendAlignment = .leading
            return scale
        }

        func updateUIView(_ scale: MKScaleView, context _: Context) {
            scale.mapView = map
        }
    }

#endif
