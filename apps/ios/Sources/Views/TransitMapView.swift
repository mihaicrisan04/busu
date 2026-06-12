import CoreLocation
import MapKit
import SwiftUI

struct TransitMapView: UIViewRepresentable {
    let vehicles: [Vehicle]
    let selectedVehicle: Vehicle?
    let routeShape: [CLLocationCoordinate2D]
    let selectedRoute: LocalRoute?
    let routeMap: [Int: LocalRoute]
    @Binding var region: MKCoordinateRegion
    @Binding var shouldCenter: Bool
    let onVehicleTap: (Vehicle) -> Void

    func makeUIView(context: Context) -> MKMapView {
        let map = MKMapView()
        map.delegate = context.coordinator
        map.showsUserLocation = true
        map.setRegion(region, animated: false)

        map.register(VehicleAnnotationView.self, forAnnotationViewWithReuseIdentifier: VehicleAnnotationView.id)
        map.register(ClusterAnnotationView.self, forAnnotationViewWithReuseIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier)

        return map
    }

    func updateUIView(_ map: MKMapView, context: Context) {
        context.coordinator.routeMap = routeMap
        context.coordinator.selectedRoute = selectedRoute
        context.coordinator.updateAnnotations(on: map, vehicles: vehicles, selected: selectedVehicle)
        context.coordinator.updateOverlay(on: map, shape: routeShape, color: selectedRoute?.color ?? .blue)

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
        var routeMap: [Int: LocalRoute] = [:]
        var selectedRoute: LocalRoute?
        private var currentAnnotations: [String: VehicleAnnotation] = [:]
        private var currentPolyline: MKPolyline?

        init(parent: TransitMapView) {
            self.parent = parent
        }

        func updateAnnotations(on map: MKMapView, vehicles: [Vehicle], selected: Vehicle?) {
            let validVehicles = vehicles.filter { $0.coordinate != nil }
            let newIds = Set(validVehicles.map { $0.id })
            let existingIds = Set(currentAnnotations.keys)

            let toRemove = existingIds.subtracting(newIds)
            let toAdd = newIds.subtracting(existingIds)
            let toUpdate = existingIds.intersection(newIds)

            for id in toRemove {
                if let annotation = currentAnnotations.removeValue(forKey: id) {
                    map.removeAnnotation(annotation)
                }
            }

            for vehicle in validVehicles where toAdd.contains(vehicle.id) {
                let shortName = routeMap[vehicle.routeId ?? 0]?.shortName
                let annotation = VehicleAnnotation(vehicle: vehicle, routeShortName: shortName)
                currentAnnotations[vehicle.id] = annotation
                map.addAnnotation(annotation)
            }

            for vehicle in validVehicles where toUpdate.contains(vehicle.id) {
                if let annotation = currentAnnotations[vehicle.id], let coord = vehicle.coordinate {
                    annotation.vehicle = vehicle
                    annotation.routeShortName = routeMap[vehicle.routeId ?? 0]?.shortName
                    UIView.animate(withDuration: 0.3) {
                        annotation.coordinate = coord
                    }
                }
            }

            for (_, annotation) in currentAnnotations {
                if let view = map.view(for: annotation) as? VehicleAnnotationView {
                    let isSelected = selected?.id == annotation.vehicle.id
                    view.setSelected(isSelected, routeColor: selectedRoute?.color)
                }
            }
        }

        func updateOverlay(on map: MKMapView, shape: [CLLocationCoordinate2D], color: Color) {
            if let old = currentPolyline {
                map.removeOverlay(old)
                currentPolyline = nil
            }

            guard !shape.isEmpty else { return }

            var coords = shape
            let polyline = ColoredPolyline(coordinates: &coords, count: coords.count)
            polyline.color = UIColor(color)
            currentPolyline = polyline
            map.addOverlay(polyline, level: .aboveRoads)
        }

        func mapView(_ map: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
            if annotation is MKUserLocation { return nil }

            if let cluster = annotation as? MKClusterAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier, for: annotation) as? ClusterAnnotationView
                    ?? ClusterAnnotationView(annotation: cluster, reuseIdentifier: MKMapViewDefaultClusterAnnotationViewReuseIdentifier)
                view.configure(cluster: cluster)
                return view
            }

            if let vehicle = annotation as? VehicleAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: VehicleAnnotationView.id, for: annotation) as? VehicleAnnotationView
                    ?? VehicleAnnotationView(annotation: vehicle, reuseIdentifier: VehicleAnnotationView.id)
                view.configure(vehicle: vehicle.vehicle, routeShortName: vehicle.routeShortName)
                return view
            }

            return nil
        }

        func mapView(_ map: MKMapView, didSelect view: MKAnnotationView) {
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
                renderer.strokeColor = polyline.color
                renderer.lineWidth = 5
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
    var routeShortName: String?

    init(vehicle: Vehicle, routeShortName: String? = nil) {
        self.vehicle = vehicle
        self.routeShortName = routeShortName
        super.init()
        coordinate = vehicle.coordinate ?? CLLocationCoordinate2D()
    }
}

class VehicleAnnotationView: MKAnnotationView {
    static let id = "Vehicle"

    private let circleView = UIView()
    private let iconView = UIImageView()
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

        iconView.frame = CGRect(x: 8, y: 8, width: 20, height: 20)
        iconView.contentMode = .scaleAspectFit
        iconView.tintColor = .label
        circleView.addSubview(iconView)

        labelView.frame = CGRect(x: 0, y: 0, width: 36, height: 36)
        labelView.textAlignment = .center
        labelView.font = .systemFont(ofSize: 12, weight: .bold)
        labelView.textColor = .label
        labelView.adjustsFontSizeToFitWidth = true
        labelView.minimumScaleFactor = 0.6
        labelView.isHidden = false
        circleView.addSubview(labelView)
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    func configure(vehicle: Vehicle, routeShortName: String? = nil) {
        clusteringIdentifier = "vehicle-cluster"
        iconView.isHidden = true
        labelView.isHidden = false
        labelView.text = routeShortName ?? vehicle.label ?? "?"
        labelView.textColor = routeColor(for: vehicle)
    }

    private func routeColor(for vehicle: Vehicle) -> UIColor {
        switch vehicle.vehicleType {
        case 0: return .systemPurple
        case 3: return .systemBlue
        case 11: return .systemGreen
        default: return .systemBlue
        }
    }

    func setSelected(_ selected: Bool, routeColor: Color?) {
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
        label.text = routeLabel(for: annotation)
        bubble.addSubview(label)

        return bubble
    }

    private func routeLabel(for annotation: VehicleAnnotation) -> String {
        annotation.routeShortName ?? annotation.vehicle.label ?? "?"
    }

    private func routeColor(for vehicle: Vehicle) -> UIColor {
        switch vehicle.vehicleType {
        case 0: return .systemPurple
        case 3: return .systemBlue
        case 11: return .systemGreen
        default: return .systemBlue
        }
    }
}

class ColoredPolyline: MKPolyline {
    var color: UIColor = .systemBlue
}
