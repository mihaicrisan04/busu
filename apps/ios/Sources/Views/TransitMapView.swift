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
        map.register(ClusterAnnotationView.self, forAnnotationViewWithReuseIdentifier: ClusterAnnotationView.id)

        return map
    }

    func updateUIView(_ map: MKMapView, context: Context) {
        context.coordinator.updateData(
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
        private let engine = VehicleClusterEngine()

        // what's currently on the map, keyed for stable diffing: solo dots by
        // vehicle id, clusters by their grid-cell id
        private var vehicleAnnotations: [String: VehicleAnnotation] = [:]
        private var clusterAnnotations: [String: VehicleClusterAnnotation] = [:]

        // annotations born this pass that viewFor should animate in (fade for a
        // dot, scale-pop for a cluster)
        private var appearingVehicleIds: Set<String> = []
        private var appearingClusterIds: Set<String> = []

        // latest inputs the engine runs against
        private var latestVehicles: [Vehicle] = []
        private var selectedId: String?
        private var selectionColor: Color?

        // recompute cadence — we own it, so MapKit never re-clusters under us
        private var lastRecompute = Date.distantPast
        private var pendingRecompute: DispatchWorkItem?
        private var cameraIdleWork: DispatchWorkItem?

        private var currentPolylines: [MKPolyline] = []
        private var currentStops: [StopAnnotation] = []
        private var stopColor: UIColor = .systemBlue
        private var overlaySignature: String?

        init(parent: TransitMapView) {
            self.parent = parent
        }

        // MARK: - Clustering

        /// Store the latest snapshot and re-cluster. A selection change clusters
        /// immediately (snappy highlight + narrowed set); plain data ticks are
        /// throttled so a burst of subscription updates can't thrash the map.
        func updateData(on map: MKMapView, vehicles: [Vehicle], selectedId: String?, selectionColor: Color?) {
            let selectionChanged = selectedId != self.selectedId || selectionColor != self.selectionColor
            latestVehicles = vehicles
            self.selectedId = selectedId
            self.selectionColor = selectionColor
            scheduleRecompute(on: map, immediate: selectionChanged)
        }

        private func scheduleRecompute(on map: MKMapView, immediate: Bool) {
            if immediate {
                pendingRecompute?.cancel()
                pendingRecompute = nil
                recompute(on: map)
                return
            }
            guard pendingRecompute == nil else { return } // already coalescing

            let minInterval = 1.0
            let elapsed = Date().timeIntervalSince(lastRecompute)
            if elapsed >= minInterval {
                recompute(on: map)
            } else {
                let work = DispatchWorkItem { [weak self, weak map] in
                    guard let self, let map else { return }
                    pendingRecompute = nil
                    recompute(on: map)
                }
                pendingRecompute = work
                DispatchQueue.main.asyncAfter(deadline: .now() + (minInterval - elapsed), execute: work)
            }
        }

        private func recompute(on map: MKMapView) {
            lastRecompute = Date()
            let rect = map.visibleMapRect
            let width = Double(map.bounds.width)
            guard width > 0, rect.size.width > 0 else { return }

            let zoomScale = width / rect.size.width
            let items = engine.clusterItems(for: latestVehicles, in: rect, zoomScale: zoomScale)
            apply(items, on: map)
        }

        /// Diff the engine's output against what's on the map and animate the
        /// transition: existing markers slide to their new spot, a dot that
        /// joins a cluster slides into that cluster's centroid and fades out, a
        /// dot that breaks off a cluster fades in where it lands, and cluster
        /// bubbles scale in / out. Everything runs one runloop turn later inside
        /// `UIView.animate` — a coordinate or view change made
        /// synchronously inside `updateUIView`'s view-update pass applies
        /// instantly (no animation), so the deferral is what makes the motion
        /// happen, on every data tick, independent of any pan/zoom. (Safe now:
        /// with no `clusteringIdentifier` there's no MapKit cluster table to
        /// race.)
        private func apply(_ items: [ClusterItem], on map: MKMapView) {
            // new state + the centroid each vanishing solo should slide into
            var newSolo: [String: Vehicle] = [:]
            var newClusters: [(id: String, coord: CLLocationCoordinate2D, members: [Vehicle])] = []
            var newCentroid: [String: CLLocationCoordinate2D] = [:]
            for item in items {
                switch item {
                case let .vehicle(vehicle):
                    newSolo[vehicle.id] = vehicle
                    newCentroid[vehicle.id] = vehicle.coordinate
                case let .cluster(id, coordinate, members):
                    newClusters.append((id, coordinate, members))
                    for member in members { newCentroid[member.id] = coordinate }
                }
            }

            var newAnnotations: [MKAnnotation] = []
            var vehicleMoves: [(VehicleAnnotation, Vehicle)] = []
            var clusterMoves: [(VehicleClusterAnnotation, CLLocationCoordinate2D, [Vehicle])] = []
            var mergingOut: [(VehicleAnnotation, CLLocationCoordinate2D)] = []
            var dissolving: [VehicleClusterAnnotation] = []

            // solos: keep & move, or spawn a fresh dot (fades in where it lands —
            // no slide, so a zoom-in split never flings it across the screen)
            var seenSolo = Set<String>()
            for (id, vehicle) in newSolo {
                seenSolo.insert(id)
                if let existing = vehicleAnnotations[id] {
                    vehicleMoves.append((existing, vehicle))
                } else {
                    let annotation = VehicleAnnotation(vehicle: vehicle)
                    vehicleAnnotations[id] = annotation
                    appearingVehicleIds.insert(id)
                    newAnnotations.append(annotation)
                }
            }
            // solos that vanished: slide into the cluster they merged into, then go
            // (snapshot keys — we mutate the dict in the loop)
            for id in Array(vehicleAnnotations.keys) where !seenSolo.contains(id) {
                guard let annotation = vehicleAnnotations.removeValue(forKey: id) else { continue }
                mergingOut.append((annotation, newCentroid[id] ?? annotation.coordinate))
            }

            // clusters: keep & move, or spawn
            var seenCluster = Set<String>()
            for cluster in newClusters {
                seenCluster.insert(cluster.id)
                if let existing = clusterAnnotations[cluster.id] {
                    clusterMoves.append((existing, cluster.coord, cluster.members))
                } else {
                    let annotation = VehicleClusterAnnotation(id: cluster.id, coordinate: cluster.coord, members: cluster.members)
                    clusterAnnotations[cluster.id] = annotation
                    appearingClusterIds.insert(cluster.id)
                    newAnnotations.append(annotation)
                }
            }
            for id in Array(clusterAnnotations.keys) where !seenCluster.contains(id) {
                guard let annotation = clusterAnnotations.removeValue(forKey: id) else { continue }
                dissolving.append(annotation)
            }

            let departing: [MKAnnotation] = mergingOut.map(\.0) + dissolving

            // everything off the view-update pass: adding here is also what lets
            // viewFor's appear animations actually animate
            DispatchQueue.main.async { [weak self, weak map] in
                guard let self, let map else { return }
                if !newAnnotations.isEmpty { map.addAnnotations(newAnnotations) }

                UIView.animate(withDuration: 0.3) {
                    for (annotation, vehicle) in vehicleMoves {
                        annotation.vehicle = vehicle
                        annotation.coordinate = vehicle.coordinate
                    }
                    for (annotation, coordinate, members) in clusterMoves {
                        annotation.members = members
                        annotation.coordinate = coordinate
                    }
                    for (annotation, destination) in mergingOut {
                        annotation.coordinate = destination
                    }
                }

                // refresh contents + selection on the markers that stayed
                for (annotation, vehicle) in vehicleMoves {
                    (map.view(for: annotation) as? VehicleAnnotationView)?.configure(vehicle: vehicle)
                }
                for (annotation, _, members) in clusterMoves {
                    (map.view(for: annotation) as? ClusterAnnotationView)?.configure(members: members)
                }
                for (key, annotation) in vehicleAnnotations {
                    (map.view(for: annotation) as? VehicleAnnotationView)?
                        .setSelected(key == selectedId, routeColor: selectionColor)
                }

                // fade merging dots out as they slide in; shrink dissolving clusters
                for (annotation, _) in mergingOut {
                    if let view = map.view(for: annotation) {
                        UIView.animate(withDuration: 0.3) { view.alpha = 0 }
                    }
                }
                for annotation in dissolving {
                    (map.view(for: annotation) as? ClusterAnnotationView)?.playDisappear()
                }

                if !departing.isEmpty {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                        map.removeAnnotations(departing)
                    }
                }
            }
        }

        /// Cluster tap → zoom to fit its members (de-cluster), the way every
        /// major map app behaves. A pile-up at one stop would collapse to a
        /// near-zero rect and zoom to the max, so floor the span.
        private func zoomToFit(_ members: [Vehicle], on map: MKMapView) {
            guard !members.isEmpty else { return }
            var rect = MKMapRect.null
            for member in members {
                let point = MKMapPoint(member.coordinate)
                rect = rect.union(MKMapRect(x: point.x, y: point.y, width: 0, height: 0))
            }
            let minSpan = map.visibleMapRect.size.width * 0.3
            if rect.size.width < minSpan || rect.size.height < minSpan {
                let center = MKMapPoint(x: rect.midX, y: rect.midY)
                rect = MKMapRect(x: center.x - minSpan / 2, y: center.y - minSpan / 2, width: minSpan, height: minSpan)
            }
            // drive the camera ourselves with a shorter duration — MapKit's own
            // `animated: true` zoom is slower than the snappy de-cluster we want
            let padded = UIEdgeInsets(top: 90, left: 70, bottom: 90, right: 70)
            UIView.animate(withDuration: 0.2, delay: 0, options: [.curveEaseOut]) {
                map.setVisibleMapRect(rect, edgePadding: padded, animated: false)
            }
        }

        // MARK: - Overlays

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
            // MapKit is mid-enumeration (vehicle animation) and crash with "mutated
            // while being enumerated".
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

        // MARK: - Stops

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

        // MARK: - MKMapViewDelegate

        func mapView(_ map: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
            if annotation is MKUserLocation { return nil }

            if let stop = annotation as? StopAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: StopAnnotationView.id, for: stop) as? StopAnnotationView
                    ?? StopAnnotationView(annotation: stop, reuseIdentifier: StopAnnotationView.id)
                view.configure(color: stopColor)
                return view
            }

            if let cluster = annotation as? VehicleClusterAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: ClusterAnnotationView.id, for: annotation) as? ClusterAnnotationView
                    ?? ClusterAnnotationView(annotation: cluster, reuseIdentifier: ClusterAnnotationView.id)
                view.alpha = 1 // reset a recycled view left faded by a dissolve
                view.configure(members: cluster.members)
                if appearingClusterIds.remove(cluster.clusterId) != nil {
                    view.playAppear()
                }
                return view
            }

            if let vehicleAnnotation = annotation as? VehicleAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: VehicleAnnotationView.id, for: annotation) as? VehicleAnnotationView
                    ?? VehicleAnnotationView(annotation: vehicleAnnotation, reuseIdentifier: VehicleAnnotationView.id)
                view.alpha = 1 // reset a recycled view left faded by a merge
                view.configure(vehicle: vehicleAnnotation.vehicle)
                view.setSelected(vehicleAnnotation.vehicle.id == selectedId, routeColor: selectionColor)
                if appearingVehicleIds.remove(vehicleAnnotation.vehicle.id) != nil {
                    // a dot breaking off a cluster: spawn at the cluster centroid
                    // (its current coordinate) and slide out to its real spot
                    view.alpha = 0
                    let destination = vehicleAnnotation.vehicle.coordinate
                    UIView.animate(withDuration: 0.3) {
                        view.alpha = 1
                        vehicleAnnotation.coordinate = destination
                    }
                }
                return view
            }

            return nil
        }

        func mapView(_ map: MKMapView, didSelect view: MKAnnotationView) {
            // let a stop keep its selection so its name callout stays up
            if view.annotation is StopAnnotation { return }
            map.deselectAnnotation(view.annotation, animated: false)

            if let cluster = view.annotation as? VehicleClusterAnnotation {
                zoomToFit(cluster.members, on: map)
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

        /// Re-cluster when the camera settles. Debounced so a continuous
        /// pan/zoom gesture recomputes once on idle, not every frame — this is
        /// also the only place we push the live region back to the binding.
        func mapView(_ map: MKMapView, regionDidChangeAnimated _: Bool) {
            cameraIdleWork?.cancel()
            let work = DispatchWorkItem { [weak self, weak map] in
                guard let self, let map else { return }
                parent.region = map.region
                recompute(on: map)
            }
            cameraIdleWork = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.18, execute: work)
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

/// Our own cluster annotation — not `MKClusterAnnotation`. We mint and place it
/// from the engine's output, so MapKit never recomputes or mutates it.
class VehicleClusterAnnotation: MKPointAnnotation {
    let clusterId: String
    var members: [Vehicle]

    init(id: String, coordinate: CLLocationCoordinate2D, members: [Vehicle]) {
        clusterId = id
        self.members = members
        super.init()
        self.coordinate = coordinate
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
        // yield to vehicle pins and to each other when crowded so MapKit thins
        // them out as you zoom out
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
        // we own density via the cluster engine — never let MapKit collision-hide
        // a dot the engine chose to show
        collisionMode = .circle
        displayPriority = .required

        frame = CGRect(x: 0, y: 0, width: 36, height: 36)
        centerOffset = CGPoint(x: 0, y: -18)
        isAccessibilityElement = true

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

    func configure(vehicle: Vehicle) {
        labelView.text = vehicle.routeShortName
        accessibilityLabel = "Route \(vehicle.routeShortName)"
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
    static let id = "Cluster"

    private var bubbleViews: [UIView] = []
    private let countLabel = UILabel()
    private let containerView = UIView()

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        collisionMode = .circle
        displayPriority = .required
        isAccessibilityElement = true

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

    func configure(members: [Vehicle]) {
        containerView.transform = .identity // clear any leftover appear/disappear scale before laying out
        bubbleViews.forEach { $0.removeFromSuperview() }
        bubbleViews.removeAll()
        countLabel.removeFromSuperview()

        let count = members.count
        accessibilityLabel = "\(count) vehicles"

        switch count {
        case 2: configureTwoVehicles(members)
        case 3: configureThreeVehicles(members)
        default: configureGrid(members, total: count)
        }
    }

    /// Pop in, scaling the *content* (not the whole annotation view, whose
    /// `centerOffset` would make it grow from an off-center point) so it reads
    /// as a clean centered pop as the member dots slide together.
    func playAppear() {
        alpha = 0
        containerView.transform = CGAffineTransform(scaleX: 0.5, y: 0.5)
        UIView.animate(withDuration: 0.26, delay: 0, options: [.curveEaseOut]) {
            self.alpha = 1
            self.containerView.transform = .identity
        }
    }

    func playDisappear() {
        UIView.animate(withDuration: 0.2, delay: 0, options: [.curveEaseIn]) {
            self.alpha = 0
            self.containerView.transform = CGAffineTransform(scaleX: 0.5, y: 0.5)
        }
    }

    private func configureTwoVehicles(_ members: [Vehicle]) {
        let size: CGFloat = 28
        frame = CGRect(x: 0, y: 0, width: 52, height: 36)
        centerOffset = CGPoint(x: 0, y: -18)
        containerView.frame = bounds

        let offsets: [(CGFloat, CGFloat)] = [(-2, 2), (24, -2)]

        for (i, member) in members.prefix(2).enumerated() {
            let bubble = createBubble(for: member, size: size)
            bubble.frame.origin = CGPoint(x: offsets[i].0, y: offsets[i].1)
            containerView.addSubview(bubble)
            bubbleViews.append(bubble)
        }
    }

    private func configureThreeVehicles(_ members: [Vehicle]) {
        let size: CGFloat = 26
        frame = CGRect(x: 0, y: 0, width: 56, height: 48)
        centerOffset = CGPoint(x: 0, y: -24)
        containerView.frame = bounds

        let offsets: [(CGFloat, CGFloat)] = [(15, 0), (0, 20), (30, 18)]

        for (i, member) in members.prefix(3).enumerated() {
            let bubble = createBubble(for: member, size: size)
            bubble.frame.origin = CGPoint(x: offsets[i].0, y: offsets[i].1)
            containerView.addSubview(bubble)
            bubbleViews.append(bubble)
        }
    }

    private func configureGrid(_ members: [Vehicle], total: Int) {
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

        // show every member up to a full 2×2; with 5+ the last slot is the "+N"
        let dotsToShow = total <= 4 ? total : 3
        for (i, member) in members.prefix(dotsToShow).enumerated() {
            let offset = offsets[i]
            let bubble = createBubble(for: member, size: size)
            bubble.frame.origin = CGPoint(x: offset.0 + offset.2, y: offset.1 + offset.3)
            containerView.addSubview(bubble)
            bubbleViews.append(bubble)
        }

        if total > 4 {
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

    private func createBubble(for vehicle: Vehicle, size: CGFloat) -> UIView {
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
        label.textColor = routeColor(for: vehicle)
        label.text = vehicle.routeShortName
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
