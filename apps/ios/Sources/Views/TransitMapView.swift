import CoreLocation
import MapKit
import SwiftUI

struct TransitMapView: UIViewRepresentable {
    let vehicles: [Vehicle]
    let selectedVehicleId: String?
    let routeShapes: [RouteShape]
    let routeStops: [PlainStopWithTime]
    let selectionColor: Color?
    @Binding var region: MKCoordinateRegion
    @Binding var shouldCenter: Bool
    let onVehicleTap: (Vehicle) -> Void

    func makeUIView(context: Context) -> MKMapView {
        let map = MKMapView()
        map.delegate = context.coordinator
        map.showsUserLocation = true
        map.setRegion(region, animated: false)

        map.register(VehicleAnnotationView.self, forAnnotationViewWithReuseIdentifier: VehicleAnnotationView.id)
        map.register(StopAnnotationView.self, forAnnotationViewWithReuseIdentifier: StopAnnotationView.id)
        map.register(ClusterAnnotationView.self, forAnnotationViewWithReuseIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier)

        return map
    }

    func updateUIView(_ map: MKMapView, context: Context) {
        context.coordinator.updateAnnotations(
            on: map,
            vehicles: vehicles,
            selectedId: selectedVehicleId,
            selectionColor: selectionColor
        )
        let vehicleLocation = vehicles.first { $0.id == selectedVehicleId }?.coordinate
        context.coordinator.updateOverlays(on: map, shapes: routeShapes, color: selectionColor ?? .blue, vehicle: vehicleLocation)
        context.coordinator.updateStops(on: map, stops: routeStops, color: selectionColor ?? .blue)

        if shouldCenter {
            DispatchQueue.main.async {
                self.shouldCenter = false
            }
            map.setRegion(region, animated: true)
        }
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(parent: self)
    }

    class Coordinator: NSObject, MKMapViewDelegate {
        let parent: TransitMapView
        private var currentAnnotations: [String: VehicleAnnotation] = [:]
        private var currentPolylines: [MKPolyline] = []
        private var currentStops: [StopAnnotation] = []
        private var stopColor: UIColor = .systemBlue
        private var overlaySignature: String?
        private var routeSelected = false

        init(parent: TransitMapView) {
            self.parent = parent
        }

        func updateAnnotations(
            on map: MKMapView,
            vehicles: [Vehicle],
            selectedId: String?,
            selectionColor: Color?
        ) {
            // While a route is selected the map shows only its vehicles — keep them
            // as individual dots instead of merging into clusters when zoomed out.
            routeSelected = selectionColor != nil
            let newIds = Set(vehicles.map { $0.id })
            let existingIds = Set(currentAnnotations.keys)

            // phase 1: removes + adds — these trigger MapKit's cluster recompute
            let removed = existingIds.subtracting(newIds).compactMap {
                currentAnnotations.removeValue(forKey: $0)
            }
            if !removed.isEmpty {
                map.removeAnnotations(removed)
            }

            var added: [VehicleAnnotation] = []
            for vehicle in vehicles where !existingIds.contains(vehicle.id) {
                let annotation = VehicleAnnotation(vehicle: vehicle)
                currentAnnotations[vehicle.id] = annotation
                added.append(annotation)
            }
            if !added.isEmpty {
                map.addAnnotations(added)
            }

            let updates = vehicles.filter { existingIds.contains($0.id) }

            // phase 2: coordinate mutations deferred one runloop turn so their KVO
            // cascade never overlaps the cluster recompute from phase 1 — MapKit
            // crashes with a mutated-while-enumerating NSConcreteHashTable otherwise
            DispatchQueue.main.async { [self] in
                for vehicle in updates {
                    guard let annotation = currentAnnotations[vehicle.id] else { continue }
                    annotation.vehicle = vehicle

                    let coordinate = vehicle.coordinate
                    if annotation.coordinate.latitude != coordinate.latitude
                        || annotation.coordinate.longitude != coordinate.longitude {
                        UIView.animate(withDuration: 0.3) {
                            annotation.coordinate = coordinate
                        }
                    }

                    // refresh visible badges in place — they otherwise update only on dequeue
                    if let view = map.view(for: annotation) as? VehicleAnnotationView {
                        view.configure(vehicle: vehicle, clustered: selectionColor == nil)
                    }
                }

                for (_, annotation) in currentAnnotations {
                    if let view = map.view(for: annotation) as? VehicleAnnotationView {
                        view.setSelected(annotation.vehicle.id == selectedId, routeColor: selectionColor)
                    }
                }
            }
        }

        func updateOverlays(on map: MKMapView, shapes: [RouteShape], color: Color, vehicle: CLLocationCoordinate2D?) {
            // Split the active line at the bus's nearest point: behind it is
            // "traveled" (dimmed, plain), ahead is "upcoming" (full + arrows).
            let active = shapes.first { $0.isActive && !$0.coordinates.isEmpty }
            let split = vehicle.flatMap { v in active.map { nearestIndex(in: $0.coordinates, to: v) } }

            // rebuild only when the route or the split point actually changes
            let signature = Self.overlaySignature(for: shapes) + "|\(split ?? -1)"
            guard signature != overlaySignature else { return }
            overlaySignature = signature

            // Build the polylines now (pure data), but defer the map mutation to its
            // own runloop turn — mutating overlays synchronously here can land while
            // MapKit is mid-enumeration (cluster recompute / vehicle animation) and
            // crash with "mutated while being enumerated" (same reason as phase 2).
            var lines: [ColoredPolyline] = []
            if !shapes.isEmpty {
                let base = UIColor(color)
                // inactive direction(s) first, underneath
                for shape in shapes where !shape.isActive && !shape.coordinates.isEmpty {
                    lines.append(coloredLine(shape.coordinates, color: base, style: .inactive))
                }
                if let active {
                    if let split, split > 0, split < active.coordinates.count - 1 {
                        lines.append(coloredLine(Array(active.coordinates[0 ... split]), color: base, style: .traveled))
                        lines.append(coloredLine(Array(active.coordinates[split...]), color: base, style: .upcoming))
                    } else {
                        lines.append(coloredLine(active.coordinates, color: base, style: .upcoming))
                    }
                }
            }

            let old = currentPolylines
            currentPolylines = lines
            DispatchQueue.main.async {
                map.removeOverlays(old)
                for line in lines {
                    map.addOverlay(line, level: .aboveRoads)
                }
            }
        }

        private func coloredLine(_ coords: [CLLocationCoordinate2D], color: UIColor, style: RouteLineStyle) -> ColoredPolyline {
            var c = coords
            let line = ColoredPolyline(coordinates: &c, count: c.count)
            line.color = color
            line.style = style
            return line
        }

        private func nearestIndex(in coords: [CLLocationCoordinate2D], to target: CLLocationCoordinate2D) -> Int {
            let t = MKMapPoint(target)
            var best = 0
            var bestDistance = Double.greatestFiniteMagnitude
            for (i, c) in coords.enumerated() {
                let d = MKMapPoint(c).distance(to: t)
                if d < bestDistance {
                    bestDistance = d
                    best = i
                }
            }
            return best
        }

        private static func overlaySignature(for shapes: [RouteShape]) -> String {
            shapes.map { s in
                let first = s.coordinates.first
                return "\(s.isActive):\(s.coordinates.count):\(first?.latitude ?? 0):\(first?.longitude ?? 0)"
            }.joined(separator: ";")
        }

        /// The active trip's stops as small markers. They only change on selection
        /// change, so diff by stopId and skip the no-op rebuilds on vehicle ticks.
        func updateStops(on map: MKMapView, stops: [PlainStopWithTime], color: Color) {
            let newIds = Set(stops.map(\.stopId))
            let existingIds = Set(currentStops.map(\.stopId))
            guard newIds != existingIds else { return }

            map.removeAnnotations(currentStops)
            stopColor = UIColor(color)
            currentStops = stops.map { StopAnnotation(stop: $0) }
            map.addAnnotations(currentStops)
        }

        func mapView(_ map: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
            if annotation is MKUserLocation { return nil }

            if let stop = annotation as? StopAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: StopAnnotationView.id, for: stop) as? StopAnnotationView
                    ?? StopAnnotationView(annotation: stop, reuseIdentifier: StopAnnotationView.id)
                view.configure(color: stopColor)
                return view
            }

            if let cluster = annotation as? MKClusterAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier, for: annotation) as? ClusterAnnotationView
                    ?? ClusterAnnotationView(annotation: cluster, reuseIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier)
                view.configure(cluster: cluster)
                return view
            }

            if let vehicle = annotation as? VehicleAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: VehicleAnnotationView.id, for: annotation) as? VehicleAnnotationView
                    ?? VehicleAnnotationView(annotation: vehicle, reuseIdentifier: VehicleAnnotationView.id)
                view.configure(vehicle: vehicle.vehicle, clustered: !routeSelected)
                return view
            }

            return nil
        }

        func mapView(_ map: MKMapView, didSelect view: MKAnnotationView) {
            // let a stop keep its selection so its name callout stays up
            if view.annotation is StopAnnotation { return }
            map.deselectAnnotation(view.annotation, animated: false)

            if let cluster = view.annotation as? MKClusterAnnotation {
                if let first = cluster.memberAnnotations.first as? VehicleAnnotation {
                    parent.onVehicleTap(first.vehicle)
                }
            } else if let annotation = view.annotation as? VehicleAnnotation {
                parent.onVehicleTap(annotation.vehicle)
            }
        }

        func mapView(_: MKMapView, rendererFor overlay: MKOverlay) -> MKOverlayRenderer {
            if let polyline = overlay as? ColoredPolyline {
                let base = polyline.color
                let renderer: MKPolylineRenderer
                switch polyline.style {
                case .upcoming:
                    renderer = UpcomingLineRenderer(polyline: polyline) // line + direction arrows
                    renderer.strokeColor = base
                    renderer.lineWidth = 7.5
                case .traveled:
                    // the route already covered — same width as the upcoming line,
                    // just a touch dimmer, and clearly above the inactive lane
                    renderer = MKPolylineRenderer(polyline: polyline)
                    renderer.strokeColor = base.withAlphaComponent(0.8)
                    renderer.lineWidth = 7.5
                case .inactive:
                    renderer = MKPolylineRenderer(polyline: polyline)
                    renderer.strokeColor = base.withAlphaComponent(0.4)
                    renderer.lineWidth = 4
                }
                renderer.lineCap = .round
                renderer.lineJoin = .round
                return renderer
            }
            return MKOverlayRenderer(overlay: overlay)
        }

        func mapView(_ map: MKMapView, regionDidChangeAnimated _: Bool) {
            parent.region = map.region
        }
    }
}

class VehicleAnnotation: MKPointAnnotation {
    var vehicle: Vehicle

    init(vehicle: Vehicle) {
        self.vehicle = vehicle
        super.init()
        coordinate = vehicle.coordinate
    }
}

class StopAnnotation: MKPointAnnotation {
    let stopId: Int

    init(stop: PlainStopWithTime) {
        stopId = stop.stopId
        super.init()
        coordinate = CLLocationCoordinate2D(latitude: stop.stopLat, longitude: stop.stopLon)
        title = stop.stopName
        subtitle = stop.arrivalTime
    }
}

class StopAnnotationView: MKAnnotationView {
    static let id = "Stop"

    private let dot = UIView()

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        // never merge into the vehicle clusters; yield to vehicle pins and to
        // each other when crowded so MapKit thins them out as you zoom out
        collisionMode = .circle
        displayPriority = .defaultLow
        canShowCallout = true

        frame = CGRect(x: 0, y: 0, width: 13, height: 13)

        dot.frame = bounds
        dot.layer.cornerRadius = bounds.width / 2
        dot.layer.borderWidth = 2
        dot.layer.borderColor = UIColor.white.cgColor
        dot.layer.shadowColor = UIColor.black.cgColor
        dot.layer.shadowOffset = CGSize(width: 0, height: 1)
        dot.layer.shadowRadius = 1.5
        dot.layer.shadowOpacity = 0.2
        addSubview(dot)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    func configure(color: UIColor) {
        dot.backgroundColor = color
    }
}

class VehicleAnnotationView: MKAnnotationView {
    static let id = "Vehicle"

    private let circleView = UIView()
    private let labelView = UILabel()
    private var isSelectedState = false

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        clusteringIdentifier = "vehicle-cluster"
        collisionMode = .circle

        frame = CGRect(x: 0, y: 0, width: 36, height: 36)
        centerOffset = CGPoint(x: 0, y: -18)

        circleView.frame = bounds
        circleView.backgroundColor = DotStyle.background
        circleView.layer.cornerRadius = 18
        circleView.layer.shadowColor = UIColor.black.cgColor
        circleView.layer.shadowOffset = CGSize(width: 0, height: 2)
        circleView.layer.shadowRadius = 4
        circleView.layer.shadowOpacity = 0.15
        addSubview(circleView)

        labelView.frame = CGRect(x: 0, y: 0, width: 36, height: 36)
        labelView.textAlignment = .center
        labelView.font = DotStyle.roundedFont(size: 13, weight: .heavy)
        labelView.textColor = .label
        labelView.adjustsFontSizeToFitWidth = true
        labelView.minimumScaleFactor = 0.6
        circleView.addSubview(labelView)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    func configure(vehicle: Vehicle, clustered: Bool) {
        // a unique id per vehicle keeps a selected route's dots from merging when
        // zoomed out — a nil clusteringIdentifier crashes MapKit's cluster grouping
        clusteringIdentifier = clustered ? "vehicle-cluster" : "solo-\(vehicle.id)"
        labelView.text = vehicle.routeShortName
        if !isSelectedState {
            labelView.textColor = routeColor(for: vehicle)
        }
    }

    private func routeColor(for vehicle: Vehicle) -> UIColor {
        switch vehicle.routeType {
        case 0: return .systemPurple
        case 3: return .systemBlue
        case 11: return .systemGreen
        default: return .systemBlue
        }
    }

    func setSelected(_ selected: Bool, routeColor: Color?) {
        guard selected != isSelectedState else { return }
        isSelectedState = selected

        UIView.animate(withDuration: 0.2) {
            if selected {
                self.circleView.backgroundColor = UIColor(routeColor ?? .blue)
                self.labelView.textColor = .white
                self.transform = CGAffineTransform(scaleX: 1.2, y: 1.2)
            } else {
                self.circleView.backgroundColor = DotStyle.background
                if let annotation = self.annotation as? VehicleAnnotation {
                    self.labelView.textColor = self.routeColor(for: annotation.vehicle)
                }
                self.transform = .identity
            }
        }
    }
}

class ClusterAnnotationView: MKAnnotationView {
    private var bubbleViews: [UIView] = []
    private let countLabel = UILabel()
    private let containerView = UIView()

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        collisionMode = .circle

        containerView.backgroundColor = .clear
        addSubview(containerView)

        countLabel.font = DotStyle.roundedFont(size: 10, weight: .heavy)
        countLabel.textColor = .white
        countLabel.textAlignment = .center
        countLabel.backgroundColor = DotStyle.countBackground
        countLabel.layer.cornerRadius = 10
        countLabel.layer.masksToBounds = true
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    func configure(cluster: MKClusterAnnotation) {
        bubbleViews.forEach { $0.removeFromSuperview() }
        bubbleViews.removeAll()
        countLabel.removeFromSuperview()

        let annotations = cluster.memberAnnotations.compactMap { $0 as? VehicleAnnotation }
        let count = annotations.count

        if count == 2 {
            configureTwoVehicles(annotations)
        } else if count == 3 {
            configureThreeVehicles(annotations)
        } else {
            configureGrid(annotations, total: count)
        }
    }

    private func configureTwoVehicles(_ annotations: [VehicleAnnotation]) {
        let size: CGFloat = 28
        frame = CGRect(x: 0, y: 0, width: 52, height: 36)
        centerOffset = CGPoint(x: 0, y: -18)
        containerView.frame = bounds

        let offsets: [(CGFloat, CGFloat)] = [(-2, 2), (24, -2)]

        for (i, annotation) in annotations.prefix(2).enumerated() {
            let bubble = createBubble(for: annotation, size: size)
            bubble.frame.origin = CGPoint(x: offsets[i].0, y: offsets[i].1)
            containerView.addSubview(bubble)
            bubbleViews.append(bubble)
        }
    }

    private func configureThreeVehicles(_ annotations: [VehicleAnnotation]) {
        let size: CGFloat = 26
        frame = CGRect(x: 0, y: 0, width: 56, height: 48)
        centerOffset = CGPoint(x: 0, y: -24)
        containerView.frame = bounds

        let offsets: [(CGFloat, CGFloat)] = [(15, 0), (0, 20), (30, 18)]

        for (i, annotation) in annotations.prefix(3).enumerated() {
            let bubble = createBubble(for: annotation, size: size)
            bubble.frame.origin = CGPoint(x: offsets[i].0, y: offsets[i].1)
            containerView.addSubview(bubble)
            bubbleViews.append(bubble)
        }
    }

    private func configureGrid(_ annotations: [VehicleAnnotation], total: Int) {
        let size: CGFloat = 26
        let gap: CGFloat = -4 // negative gap for tighter, overlapping layout
        let gridSize = size * 2 + gap

        frame = CGRect(x: 0, y: 0, width: gridSize + 12, height: gridSize + 12)
        centerOffset = CGPoint(x: 0, y: -(gridSize + 12) / 2)
        containerView.frame = bounds

        let baseX: CGFloat = 6
        let baseY: CGFloat = 6
        let offsets: [(CGFloat, CGFloat, CGFloat, CGFloat)] = [
            (baseX - 1, baseY + 1, -2, 0),
            (baseX + size + gap + 2, baseY - 1, 1, -1),
            (baseX + 1, baseY + size + gap + 2, -1, 2),
            (baseX + size + gap, baseY + size + gap, 0, 0)
        ]

        for (i, annotation) in annotations.prefix(3).enumerated() {
            let offset = offsets[i]
            let bubble = createBubble(for: annotation, size: size)
            bubble.frame.origin = CGPoint(x: offset.0 + offset.2, y: offset.1 + offset.3)
            containerView.addSubview(bubble)
            bubbleViews.append(bubble)
        }

        if total > 3 {
            let offset = offsets[3]
            let remaining = total - 3
            countLabel.text = "+\(remaining)"
            countLabel.font = DotStyle.roundedFont(size: remaining >= 100 ? 8 : 10, weight: .heavy)
            countLabel.adjustsFontSizeToFitWidth = true
            countLabel.minimumScaleFactor = 0.7
            countLabel.frame = CGRect(x: offset.0, y: offset.1, width: size, height: size)
            countLabel.layer.cornerRadius = size / 2
            containerView.addSubview(countLabel)
        }
    }

    private func createBubble(for annotation: VehicleAnnotation, size: CGFloat) -> UIView {
        let bubble = UIView(frame: CGRect(x: 0, y: 0, width: size, height: size))
        bubble.backgroundColor = DotStyle.background
        bubble.layer.cornerRadius = size / 2
        bubble.layer.shadowColor = UIColor.black.cgColor
        bubble.layer.shadowOffset = CGSize(width: 0, height: 1)
        bubble.layer.shadowRadius = 2
        bubble.layer.shadowOpacity = 0.15

        let label = UILabel(frame: bubble.bounds)
        label.textAlignment = .center
        label.font = DotStyle.roundedFont(size: size * 0.42, weight: .heavy)
        label.textColor = routeColor(for: annotation.vehicle)
        label.text = annotation.vehicle.routeShortName
        bubble.addSubview(label)

        return bubble
    }

    private func routeColor(for vehicle: Vehicle) -> UIColor {
        switch vehicle.routeType {
        case 0: return .systemPurple
        case 3: return .systemBlue
        case 11: return .systemGreen
        default: return .systemBlue
        }
    }
}

enum RouteLineStyle {
    case upcoming // ahead of the bus — full width + direction arrows
    case traveled // behind the bus — plain, dimmed
    case inactive // opposite direction — thinner, dimmer
}

class ColoredPolyline: MKPolyline {
    var color: UIColor = .systemBlue
    var style: RouteLineStyle = .upcoming
}

/// The upcoming segment: the colored line plus filled white arrowheads stamped
/// along it (sized/spaced in screen points ÷ zoomScale so they stay constant as
/// you zoom), each pointing in the travel direction.
class UpcomingLineRenderer: MKPolylineRenderer {
    override func draw(_ mapRect: MKMapRect, zoomScale: MKZoomScale, in context: CGContext) {
        super.draw(mapRect, zoomScale: zoomScale, in: context) // the colored line

        let count = polyline.pointCount
        guard count > 1 else { return }
        let mapPoints = polyline.points()

        var pts = [CGPoint]()
        pts.reserveCapacity(count)
        for i in 0 ..< count {
            pts.append(point(for: mapPoints[i]))
        }

        let spacing = 62 / zoomScale
        let length = 11 / zoomScale
        let halfWidth = 5.5 / zoomScale
        context.setFillColor(UIColor.white.withAlphaComponent(0.9).cgColor)

        var sinceLast = spacing * 0.5
        for i in 1 ..< count {
            let a = pts[i - 1], b = pts[i]
            let dx = b.x - a.x, dy = b.y - a.y
            let segment = hypot(dx, dy)
            guard segment > 0 else { continue }
            let ux = dx / segment, uy = dy / segment
            var traveled: CGFloat = 0
            while sinceLast + (segment - traveled) >= spacing {
                traveled += spacing - sinceLast
                sinceLast = 0
                fillArrow(at: CGPoint(x: a.x + ux * traveled, y: a.y + uy * traveled),
                          ux: ux, uy: uy, length: length, halfWidth: halfWidth, in: context)
            }
            sinceLast += segment - traveled
        }
    }

    private func fillArrow(at c: CGPoint, ux: CGFloat, uy: CGFloat, length: CGFloat, halfWidth: CGFloat, in context: CGContext) {
        let px = -uy, py = ux // perpendicular to the heading
        let tip = CGPoint(x: c.x + ux * length * 0.6, y: c.y + uy * length * 0.6)
        let backX = c.x - ux * length * 0.4, backY = c.y - uy * length * 0.4
        context.move(to: CGPoint(x: backX + px * halfWidth, y: backY + py * halfWidth))
        context.addLine(to: tip)
        context.addLine(to: CGPoint(x: backX - px * halfWidth, y: backY - py * halfWidth))
        context.closePath()
        context.fillPath()
    }
}

/// Shared dot styling: theme-aware backgrounds + Apple's rounded label font.
private enum DotStyle {
    /// white in light mode, Apple-Maps-style dark gray in dark mode
    static let background = UIColor { traits in
        traits.userInterfaceStyle == .dark ? UIColor(white: 0.20, alpha: 1) : .white
    }

    /// the cluster "+N" badge — a dimmer gray in light, a darker gray in dark
    static let countBackground = UIColor { traits in
        traits.userInterfaceStyle == .dark ? UIColor(white: 0.32, alpha: 1) : UIColor(white: 0.56, alpha: 1)
    }

    static func roundedFont(size: CGFloat, weight: UIFont.Weight) -> UIFont {
        let base = UIFont.systemFont(ofSize: size, weight: weight)
        guard let descriptor = base.fontDescriptor.withDesign(.rounded) else { return base }
        return UIFont(descriptor: descriptor, size: size)
    }
}
