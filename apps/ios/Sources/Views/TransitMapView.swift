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
        context.coordinator.updateOverlays(on: map, shapes: routeShapes, color: selectionColor ?? .blue)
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

        init(parent: TransitMapView) {
            self.parent = parent
        }

        func updateAnnotations(
            on map: MKMapView,
            vehicles: [Vehicle],
            selectedId: String?,
            selectionColor: Color?
        ) {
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
                        view.configure(vehicle: vehicle)
                    }
                }

                for (_, annotation) in currentAnnotations {
                    if let view = map.view(for: annotation) as? VehicleAnnotationView {
                        view.setSelected(annotation.vehicle.id == selectedId, routeColor: selectionColor)
                    }
                }
            }
        }

        func updateOverlays(on map: MKMapView, shapes: [RouteShape], color: Color) {
            if !currentPolylines.isEmpty {
                map.removeOverlays(currentPolylines)
                currentPolylines = []
            }

            let base = UIColor(color)
            // Inactive direction added first so the active line draws on top.
            let ordered = shapes.filter { !$0.isActive } + shapes.filter(\.isActive)
            for shape in ordered where !shape.coordinates.isEmpty {
                var coords = shape.coordinates
                let polyline = ColoredPolyline(coordinates: &coords, count: coords.count)
                polyline.color = base
                polyline.isActive = shape.isActive
                currentPolylines.append(polyline)
                map.addOverlay(polyline, level: .aboveRoads)
            }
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
                view.configure(vehicle: vehicle.vehicle)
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
                let renderer = MKPolylineRenderer(polyline: polyline)
                renderer.strokeColor = polyline.isActive
                    ? polyline.color
                    : polyline.color.withAlphaComponent(0.35)
                renderer.lineWidth = polyline.isActive ? 5 : 4
                renderer.lineCap = .round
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
        circleView.backgroundColor = .white
        circleView.layer.cornerRadius = 18
        circleView.layer.shadowColor = UIColor.black.cgColor
        circleView.layer.shadowOffset = CGSize(width: 0, height: 2)
        circleView.layer.shadowRadius = 4
        circleView.layer.shadowOpacity = 0.15
        addSubview(circleView)

        labelView.frame = CGRect(x: 0, y: 0, width: 36, height: 36)
        labelView.textAlignment = .center
        labelView.font = .systemFont(ofSize: 12, weight: .bold)
        labelView.textColor = .label
        labelView.adjustsFontSizeToFitWidth = true
        labelView.minimumScaleFactor = 0.6
        circleView.addSubview(labelView)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    func configure(vehicle: Vehicle) {
        clusteringIdentifier = "vehicle-cluster"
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
                self.circleView.backgroundColor = .white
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

        countLabel.font = .systemFont(ofSize: 10, weight: .bold)
        countLabel.textColor = .white
        countLabel.textAlignment = .center
        countLabel.backgroundColor = UIColor.systemGray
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
            countLabel.font = remaining >= 100 ? .systemFont(ofSize: 8, weight: .bold) : .systemFont(ofSize: 10, weight: .bold)
            countLabel.adjustsFontSizeToFitWidth = true
            countLabel.minimumScaleFactor = 0.7
            countLabel.frame = CGRect(x: offset.0, y: offset.1, width: size, height: size)
            countLabel.layer.cornerRadius = size / 2
            containerView.addSubview(countLabel)
        }
    }

    private func createBubble(for annotation: VehicleAnnotation, size: CGFloat) -> UIView {
        let bubble = UIView(frame: CGRect(x: 0, y: 0, width: size, height: size))
        bubble.backgroundColor = .white
        bubble.layer.cornerRadius = size / 2
        bubble.layer.shadowColor = UIColor.black.cgColor
        bubble.layer.shadowOffset = CGSize(width: 0, height: 1)
        bubble.layer.shadowRadius = 2
        bubble.layer.shadowOpacity = 0.15

        let label = UILabel(frame: bubble.bounds)
        label.textAlignment = .center
        label.font = .systemFont(ofSize: size * 0.4, weight: .bold)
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

class ColoredPolyline: MKPolyline {
    var color: UIColor = .systemBlue
    var isActive = true
}
