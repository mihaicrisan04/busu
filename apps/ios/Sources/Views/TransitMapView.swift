import CoreLocation
import MapKit
import os
import SwiftUI

struct TransitMapView: UIViewRepresentable {
    let vehicles: [Vehicle]
    let selectedVehicleId: String?
    /// The open line: tells a new line from the same one after a bus moved along it.
    let routeLineId: Int?
    let routeShapes: [RouteShape]
    /// The open station's lines, faint and thin under everything else.
    let stationRoutes: [StationRoute]
    let routeStops: [PlainStopWithTime]
    /// Minutes until the open bus reaches each stop still ahead of it, by stop id.
    let routeStopMinutes: [Int: Int]
    let selectionColor: Color?
    /// Trips on the sheet's viewed direction — those buses' chips get the tint.
    let activeDirectionTripIds: Set<String>
    /// Every physical stop — drawn as a faint station layer when zoomed in and no
    /// route is selected (viewport-culled). Empty hides the layer.
    let stations: [PlainStop]
    /// The focused stop (from a sheet stop tap or a station tap) — its pin shows
    /// the active state.
    let selectedStopId: Int?
    /// How buses are drawn (circle+number vs icon+number rounded rect).
    let vehiclePinStyle: VehiclePinStyle
    /// The base map under the buses.
    let mapType: MapType
    /// The brand tone the markers, lines and stops are drawn in; a flip restyles them.
    let tone: BrandTone
    /// Groups the buses; swapping it re-clusters right away.
    let clusterEngine: VehicleClusterEngine
    /// Where MapKit's logo and legal link sit above the bottom edge. Pinned by
    /// the host, so hiding the tab bar under a sheet doesn't move them.
    let attributionInset: CGFloat
    /// Where the map starts.
    let initialRegion: MKCoordinateRegion
    /// The latest place to fly to; run once per command.
    let cameraMove: CameraMove?
    /// The camera came to rest: after a pan, a zoom or a flight.
    let onRegionSettled: (MKCoordinateRegion) -> Void
    let onVehicleTap: (Vehicle) -> Void
    let onStationTap: (PlainStop) -> Void
    /// The tapped route stop's label was tapped.
    let onRouteStopOpen: (PlainStopWithTime) -> Void
    /// Location button tapped while access is denied/restricted — the host
    /// shows the recovery path (Settings deep link) instead of a silent no-op.
    let onLocationDenied: () -> Void
    /// The map type button was tapped.
    let onMapTypeTap: () -> Void

    func makeUIView(context: Context) -> MKMapView {
        let map = MKMapView()
        map.delegate = context.coordinator
        map.showsUserLocation = true
        map.showsCompass = false // replaced by our own MKCompassButton (placement control)
        map.insetsLayoutMarginsFromSafeArea = false
        context.coordinator.updateMapType(on: map, to: mapType)
        map.setRegion(initialRegion, animated: false)
        context.coordinator.ranMove = cameraMove?.id

        map.register(VehicleAnnotationView.self, forAnnotationViewWithReuseIdentifier: VehicleAnnotationView.id)
        map.register(RouteStopAnnotationView.self, forAnnotationViewWithReuseIdentifier: RouteStopAnnotationView.reuseId)
        map.register(StationAnnotationView.self, forAnnotationViewWithReuseIdentifier: StationAnnotationView.reuseId)
        map.register(StationClusterAnnotationView.self, forAnnotationViewWithReuseIdentifier: StationClusterAnnotationView.reuseId)
        map.register(ClusterAnnotationView.self, forAnnotationViewWithReuseIdentifier: ClusterAnnotationView.id)

        addControls(to: map, coordinator: context.coordinator)
        return map
    }

    /// The map type and location buttons in one capsule top-right, the compass
    /// under it only while the map is turned (top inset matches the settings
    /// button so they line up).
    private func addControls(to map: MKMapView, coordinator: Coordinator) {
        let mapTypeButton = MapControlCapsule.mapTypeButton()
        mapTypeButton.addAction(UIAction { [weak coordinator] _ in coordinator?.parent.onMapTypeTap() }, for: .touchUpInside)
        let capsule = MapControlCapsule(buttons: [mapTypeButton, coordinator.makeLocationButton(for: map)])

        // Pinned on its own, not stacked with the capsule: the compass fades in
        // place as it shows and hides, and never moves the capsule.
        let compass = MKCompassButton(mapView: map)
        compass.compassVisibility = .adaptive

        for control in [capsule, compass] {
            control.translatesAutoresizingMaskIntoConstraints = false
            map.addSubview(control)
        }
        NSLayoutConstraint.activate([
            capsule.trailingAnchor.constraint(equalTo: map.safeAreaLayoutGuide.trailingAnchor, constant: -16),
            capsule.topAnchor.constraint(equalTo: map.safeAreaLayoutGuide.topAnchor, constant: 8),
            compass.centerXAnchor.constraint(equalTo: capsule.centerXAnchor),
            compass.topAnchor.constraint(equalTo: capsule.bottomAnchor, constant: 10)
        ])
    }

    func updateUIView(_ map: MKMapView, context: Context) {
        RenderProbe.hit("TransitMapView.update")
        MapProbe.mark("Map update")
        context.coordinator.parent = self
        context.coordinator.updateMapType(on: map, to: mapType)
        if map.layoutMargins.bottom != attributionInset {
            map.layoutMargins = UIEdgeInsets(top: 0, left: 0, bottom: attributionInset, right: 0)
        }
        context.coordinator.updateData(
            on: map,
            vehicles: vehicles,
            selectedId: selectedVehicleId,
            selectionColor: selectionColor,
            activeTripIds: activeDirectionTripIds,
            pinStyle: vehiclePinStyle,
            engine: clusterEngine,
            tone: tone
        )
        let vehicleLocation = vehicles.first { $0.id == selectedVehicleId }?.coordinate
        context.coordinator.updateOverlays(
            on: map, routeId: routeLineId, shapes: routeShapes, color: selectionColor ?? .blue,
            vehicle: vehicleLocation, followsBus: selectedVehicleId != nil
        )
        context.coordinator.updateStationRoutes(on: map, routes: stationRoutes, tone: tone)
        context.coordinator.updateStops(on: map, stops: routeStops, color: selectionColor ?? .blue)
        context.coordinator.updateStopMinutes(on: map, minutes: routeStopMinutes)
        // stations are secondary context — only with no active route selection
        context.coordinator.updateStations(on: map, stations: stations, allowed: selectionColor == nil)
        context.coordinator.updateStopSelection(on: map, selectedStopId: selectedStopId)

        if let cameraMove, cameraMove.id != context.coordinator.ranMove {
            context.coordinator.ranMove = cameraMove.id
            MapProbe.mark("Camera requested")
            if !MapProbe.options.camera {
                map.setRegion(cameraMove.region, animated: false)
                MapProbe.mark("Camera snapped")
                context.coordinator.landingSpan = nil
                return
            }
            map.setRegion(cameraMove.region, animated: true)
            context.coordinator.landingSpan = Self.diagonal(of: map.regionThatFits(cameraMove.region))
        }
    }

    private static func diagonal(of region: MKCoordinateRegion) -> Double {
        let center = region.center, span = region.span
        let topLeft = MKMapPoint(CLLocationCoordinate2D(latitude: center.latitude + span.latitudeDelta / 2, longitude: center.longitude - span.longitudeDelta / 2))
        let bottomRight = MKMapPoint(CLLocationCoordinate2D(latitude: center.latitude - span.latitudeDelta / 2, longitude: center.longitude + span.longitudeDelta / 2))
        return hypot(bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(parent: self)
    }

    class Coordinator: NSObject, MKMapViewDelegate {
        var parent: TransitMapView
        /// The last camera command run.
        var ranMove: Int?
        /// The diagonal of the view the camera is flying to, until it lands.
        var landingSpan: Double?
        private var engine = VehicleClusterEngine()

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
        private var activeTripIds: Set<String> = []
        private var tone = BrandTheme.shared.tone

        /// recompute cadence — we own it, so MapKit never re-clusters under us
        private var lastRecompute = Date.distantPast
        /// A pass was skipped because the map had no size yet.
        private var needsRecompute = false
        private var pendingRecompute: DispatchWorkItem?
        private var cameraIdleWork: DispatchWorkItem?

        private var currentPolylines: [ColoredPolyline] = []
        private var routeLine: RouteLineSnapshot?
        /// The active shape's point nearest the tapped bus; 0 without one.
        private var routeSplit = 0
        private var leavingPolylines: [ColoredPolyline] = []
        private var drawingIn: [ColoredPolyline] = []
        private var routeZoom = RouteLineZoom.street
        private var routeAnimation: FrameAnimation?
        private var currentStationRoutes: [StationRoutesOverlay] = []
        private var stationRoutesSignature: String?
        private var currentStops: [StopAnnotation] = []
        private var stopColor: UIColor = .systemBlue
        private var stopMinutes: [Int: Int] = [:]

        // global station layer — shown zoomed in with no selection, keyed by stopId
        private var latestStations: [PlainStop] = []
        private var stationsAllowed = false
        private var stationSoloCutoff = VehicleClusterEngine.current.soloBelowMetersPerPoint
        /// The station layer's markers by `StationItem.id`: lone stations and groups.
        private var currentStations: [String: MKAnnotation] = [:]
        /// region span (latitudeDelta) below which the station layer appears
        private let stationZoomThreshold = 0.02
        private weak var tipStation: StationAnnotationView?

        /// the stop pin drawn in the active state (route-stop or station)
        private var selectedStopId: Int?

        /// how solo bus pins are drawn (user setting)
        private var vehiclePinStyle: VehiclePinStyle = .minimal

        private var mapType: MapType?

        private let locationManager = CLLocationManager()
        private weak var locationButton: UIButton?

        init(parent: TransitMapView) {
            self.parent = parent
        }

        // MARK: - Location

        /// How much city sits across the screen after a locate: street level,
        /// a few blocks around you. Sits past the engine's solo cut-off, so the
        /// buses at your stop show one by one.
        private static let locateSpanMeters: CLLocationDistance = 250

        /// A cluster whose members fit inside this is a pile-up at one stop;
        /// tapping it jumps straight to street level instead of stepping in.
        private static let pileUpMeters: CLLocationDistance = 60

        /// Streets and their names only: shops, restaurants and Apple's own
        /// transit stops would compete with our buses and stations.
        func updateMapType(on map: MKMapView, to type: MapType) {
            guard type != mapType else { return }
            mapType = type
            let configuration = MKStandardMapConfiguration()
            configuration.pointOfInterestFilter = .excludingAll
            configuration.showsTraffic = type.showsTraffic
            map.preferredConfiguration = configuration
        }

        /// The capsule's location button: cycles user tracking none → follow →
        /// follow-with-heading, mirroring the system tracking button. Entering
        /// a follow mode also zooms right in on the fix — follow alone keeps
        /// whatever zoom the map had.
        func makeLocationButton(for map: MKMapView) -> UIButton {
            let button = MapControlCapsule.locationButton()
            button.addAction(UIAction { [weak self, weak map] _ in
                guard let self, let map else { return }
                let status = locationManager.authorizationStatus
                if status == .denied || status == .restricted {
                    parent.onLocationDenied()
                    return
                }
                let next: MKUserTrackingMode
                switch map.userTrackingMode {
                case .none: next = .follow
                case .follow: next = .followWithHeading
                default: next = .none
                }
                if next != .none, let fix = map.userLocation.location {
                    let region = MKCoordinateRegion(
                        center: fix.coordinate,
                        latitudinalMeters: Self.locateSpanMeters,
                        longitudinalMeters: Self.locateSpanMeters
                    )
                    map.setRegion(region, animated: true)
                }
                map.setUserTrackingMode(next, animated: true)
            }, for: .touchUpInside)
            locationButton = button
            return button
        }

        /// Fade the glyph when the tracking state changes.
        func mapView(_: MKMapView, didChange mode: MKUserTrackingMode, animated _: Bool) {
            let symbol: String
            switch mode {
            case .none: symbol = "location"
            case .follow: symbol = "location.fill"
            case .followWithHeading: symbol = "location.north.line.fill"
            @unknown default: symbol = "location"
            }
            guard let button = locationButton else { return }
            UIView.transition(with: button, duration: 0.2, options: .transitionCrossDissolve) {
                button.configuration?.image = UIImage(systemName: symbol)
            }
        }

        // MARK: - Clustering

        /// Store the latest snapshot and re-cluster. A selection or engine change clusters
        /// immediately (snappy highlight + narrowed set); plain data ticks are
        /// throttled so a burst of subscription updates can't thrash the map.
        func updateData(
            on map: MKMapView,
            vehicles: [Vehicle],
            selectedId: String?,
            selectionColor: Color?,
            activeTripIds: Set<String>,
            pinStyle: VehiclePinStyle,
            engine: VehicleClusterEngine,
            tone: BrandTone
        ) {
            let selectionChanged = selectedId != self.selectedId
                || selectionColor != self.selectionColor
                || activeTripIds != self.activeTripIds
            let engineChanged = engine != self.engine
            let styleChanged = pinStyle != vehiclePinStyle
            let toneChanged = tone != self.tone
            // the screen around the map redraws for its own reasons: with the
            // same buses and selection there is nothing to lay out again
            let changed = selectionChanged || engineChanged || styleChanged || toneChanged
                || needsRecompute || vehicles != latestVehicles
            guard changed else { return }
            self.engine = engine
            self.tone = tone
            latestVehicles = vehicles
            self.selectedId = selectedId
            self.selectionColor = selectionColor
            self.activeTripIds = activeTripIds
            vehiclePinStyle = pinStyle
            if styleChanged || toneChanged {
                restyleVehicles(on: map)
            }
            if toneChanged, let selectionColor {
                recolorRoute(on: map, color: UIColor(selectionColor))
            }
            if toneChanged {
                markOpenStop(on: map, animated: false)
            }
            scheduleRecompute(on: map, immediate: selectionChanged || engineChanged || toneChanged)
        }

        /// Reconfigure on-screen solo pins after a live style toggle (pins added
        /// later pick the style up straight from `viewFor`).
        private func restyleVehicles(on map: MKMapView) {
            for (id, annotation) in vehicleAnnotations {
                guard let view = map.view(for: annotation) as? VehicleAnnotationView else { continue }
                view.configure(vehicle: annotation.vehicle, style: vehiclePinStyle, offDirection: annotation.vehicle.runsOtherDirection(than: activeTripIds))
                view.setSelected(id == selectedId, routeColor: selectionColor)
            }
        }

        /// Repaint the selected route's lines and stops in the new tone.
        private func recolorRoute(on map: MKMapView, color: UIColor) {
            for line in currentPolylines + leavingPolylines {
                line.color = color
                restyle(line, on: map)
            }
            stopColor = color
            for stop in currentStops {
                (map.view(for: stop) as? StopAnnotationView)?.configure(color: color)
            }
            refreshLabels(on: map)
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
            needsRecompute = !(width > 0 && rect.size.width > 0)
            guard !needsRecompute else { return }

            let zoomScale = width / rect.size.width
            MapProbe.mark("Cluster start")
            let items = engine.clusterItems(for: latestVehicles, in: rect, zoomScale: zoomScale, selectedId: selectedId)
            MapProbe.mark("Cluster end")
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
                    for member in members {
                        newCentroid[member.id] = coordinate
                    }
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

            MapProbe.count("Markers added", newAnnotations.count)
            MapProbe.count("Markers removed", mergingOut.count + dissolving.count)
            let departing: [MKAnnotation] = mergingOut.map(\.0) + dissolving

            // everything off the view-update pass: adding here is also what lets
            // viewFor's appear animations actually animate
            DispatchQueue.main.async { [weak self, weak map] in
                guard let self, let map else { return }
                let animate = MapProbe.options.vehicles
                if !animate {
                    appearingClusterIds.removeAll()
                    appearingVehicleIds.removeAll()
                }
                if !newAnnotations.isEmpty {
                    map.addAnnotations(newAnnotations)
                }

                UIView.animate(withDuration: animate ? 0.3 : 0) {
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
                    (map.view(for: annotation) as? VehicleAnnotationView)?
                        .configure(vehicle: vehicle, style: vehiclePinStyle, offDirection: vehicle.runsOtherDirection(than: activeTripIds))
                }
                for (annotation, _, members) in clusterMoves {
                    (map.view(for: annotation) as? ClusterAnnotationView)?.configure(members: members, activeTripIds: activeTripIds)
                }
                for (key, annotation) in vehicleAnnotations {
                    (map.view(for: annotation) as? VehicleAnnotationView)?
                        .setSelected(key == selectedId, routeColor: selectionColor, animated: animate)
                }

                if !animate {
                    map.removeAnnotations(departing)
                    return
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
        /// near-zero rect and zoom to the max, so it lands at street level
        /// instead, where every bus is its own marker.
        private func zoomToFit(_ coordinates: [CLLocationCoordinate2D], on map: MKMapView) {
            guard !coordinates.isEmpty else { return }
            var rect = MKMapRect.null
            for coordinate in coordinates {
                let point = MKMapPoint(coordinate)
                rect = rect.union(MKMapRect(x: point.x, y: point.y, width: 0, height: 0))
            }
            let center = MKMapPoint(x: rect.midX, y: rect.midY)
            let diagonal = MKMapPoint(x: rect.minX, y: rect.minY).distance(to: MKMapPoint(x: rect.maxX, y: rect.maxY))
            if diagonal < Self.pileUpMeters {
                let region = MKCoordinateRegion(
                    center: center.coordinate,
                    latitudinalMeters: Self.locateSpanMeters,
                    longitudinalMeters: Self.locateSpanMeters
                )
                map.setRegion(region, animated: true)
                return
            }
            let minSpan = map.visibleMapRect.size.width * 0.3
            if rect.size.width < minSpan || rect.size.height < minSpan {
                rect = MKMapRect(x: center.x - minSpan / 2, y: center.y - minSpan / 2, width: minSpan, height: minSpan)
            }
            map.setVisibleMapRect(rect, edgePadding: UIEdgeInsets(top: 90, left: 70, bottom: 90, right: 70), animated: true)
        }

        // MARK: - Overlays

        /// The open line is built once. A bus moving along it only moves where
        /// "traveled" (dimmed) ends and "upcoming" (full, with arrows) starts.
        func updateOverlays(
            on map: MKMapView, routeId: Int?, shapes: [RouteShape], color: Color,
            vehicle: CLLocationCoordinate2D?, followsBus: Bool
        ) {
            let line = RouteLineSnapshot(routeId: routeId, shapes: shapes)
            let change = RouteLineChange.between(routeLine, line)
            routeLine = line

            let active = shapes.first { $0.isActive && !$0.coordinates.isEmpty }
            let nearest = vehicle.flatMap { v in active.map { nearestIndex(in: $0.coordinates, to: v) } }
            // a followed bus missing from one update keeps its place on the line
            let split = nearest ?? (change == .none && followsBus ? routeSplit : 0)
            let splitMoved = split != routeSplit
            routeSplit = split

            // a line that stays follows its bus
            if splitMoved, change == .none || change.addsDirections, let active {
                moveSplit(to: split, in: active.coordinates, on: map)
            }

            switch change {
            case .none:
                break
            case .remove:
                swapRoute(on: map, for: [], motion: .fadeOut)
            case .add, .replace:
                swapRoute(on: map, for: routeLines(for: shapes, active: active, color: UIColor(color), split: split), motion: .drawIn)
            case .switchDirection:
                swapRoute(on: map, for: routeLines(for: shapes, active: active, color: UIColor(color), split: split), motion: .none)
            case let .addDirections(added):
                let arrived = shapes.filter { added.contains($0.directionId) }
                let lines = routeLines(for: arrived, active: arrived.first { $0.directionId == active?.directionId }, color: UIColor(color), split: split)
                addToRoute(lines, on: map)
            }
        }

        /// Inactive directions underneath, then the active one: traveled, upcoming, its arrows.
        private func routeLines(for shapes: [RouteShape], active: RouteShape?, color: UIColor, split: Int) -> [ColoredPolyline] {
            MapProbe.mark("Build polylines")
            defer { MapProbe.mark("Polylines built") }
            var lines = shapes
                .filter { !$0.isActive && !$0.coordinates.isEmpty }
                .map { coloredLine($0.coordinates, color: color, style: .inactive) }
            if let active {
                lines += ColoredPolyline.openLine(
                    active.coordinates, color: color, split: split, zoom: routeZoom, arrows: MapProbe.options.chevrons
                )
            }
            return lines
        }

        /// Deferred to its own runloop turn: mutating overlays synchronously in an
        /// update pass can land while MapKit is mid-enumeration (vehicle animation)
        /// and crash with "mutated while being enumerated".
        private func swapRoute(on map: MKMapView, for lines: [ColoredPolyline], motion: RouteMotion) {
            let old = currentPolylines
            currentPolylines = lines
            let skip = UIAccessibility.isReduceMotionEnabled || (motion == .drawIn && !MapProbe.options.draw)
            let effectiveMotion = skip ? RouteMotion.none : motion
            if effectiveMotion == .drawIn {
                lines.forEach { $0.setDrawIn(0, across: 0) }
            }
            DispatchQueue.main.async { [self] in
                stopRouteAnimation(on: map)
                guard effectiveMotion != .fadeOut else { return fadeOut(old, on: map) }
                map.removeOverlays(old)
                for line in lines {
                    map.addOverlay(line, level: .aboveRoads)
                }
                if effectiveMotion == .drawIn {
                    drawIn(lines, on: map)
                }
            }
        }

        /// Directions whose points loaded later join the line, and its draw-in
        /// when one is running, without redrawing what is already there.
        private func addToRoute(_ lines: [ColoredPolyline], on map: MKMapView) {
            let animated = !UIAccessibility.isReduceMotionEnabled && MapProbe.options.draw
            if animated {
                lines.forEach { $0.setDrawIn(0, across: 0) }
            }
            let inactive = lines.filter { $0.style == .inactive }
            let active = lines.filter { $0.style != .inactive }
            currentPolylines = inactive + currentPolylines + active
            DispatchQueue.main.async { [self] in
                inactive.forEach { map.insertOverlay($0, at: 0, level: .aboveRoads) }
                active.forEach { map.addOverlay($0, level: .aboveRoads) }
                guard animated else { return }
                if drawingIn.isEmpty {
                    drawIn(lines, on: map)
                } else {
                    drawingIn += lines
                }
            }
        }

        /// Progress never touches SwiftUI state: it goes straight to the lines' renderers.
        /// The strokes grow across the view the camera lands on: measured against the
        /// view mid-flight, they would shrink back along the streets as it zooms in.
        private func drawIn(_ lines: [ColoredPolyline], on map: MKMapView) {
            drawingIn = lines
            MapProbe.mark("Draw started")
            let duration = MapProbe.options.slow ? 3.6 : 1.8
            routeAnimation = FrameAnimation(duration: duration) { [weak self, weak map] progress in
                guard let self, let map else { return }
                let span = landingSpan ?? hypot(map.visibleMapRect.width, map.visibleMapRect.height)
                for line in drawingIn {
                    #if DEBUG
                        let reveal = line.style == .arrows && line.opacity == 0
                    #endif
                    line.setDrawIn(progress, across: span)
                    #if DEBUG
                        if reveal, line.opacity > 0 {
                            MapProbe.mark("Chevrons enabled")
                        }
                    #endif
                    restyle(line, on: map)
                }
            } finish: { [weak self] in
                MapProbe.mark("Draw finished")
                self?.drawingIn = []
                self?.routeAnimation = nil
            }
            routeAnimation?.start()
        }

        private func fadeOut(_ lines: [ColoredPolyline], on map: MKMapView) {
            MapProbe.mark("Fade started")
            leavingPolylines = lines
            routeAnimation = FrameAnimation(duration: 0.25) { [weak self, weak map] progress in
                guard let self, let map else { return }
                for line in leavingPolylines {
                    line.fade = 1 - progress
                    restyle(line, on: map)
                }
            } finish: { [weak self, weak map] in
                MapProbe.mark("Fade finished")
                guard let self, let map else { return }
                stopRouteAnimation(on: map)
            }
            routeAnimation?.start()
        }

        /// A line caught fading out is taken off the map.
        private func stopRouteAnimation(on map: MKMapView) {
            routeAnimation?.cancel()
            routeAnimation = nil
            drawingIn = []
            map.removeOverlays(leavingPolylines)
            leavingPolylines = []
        }

        /// A line not on the map yet picks its look up when its renderer is made.
        private func restyle(_ line: ColoredPolyline, on map: MKMapView) {
            guard let renderer = map.renderer(for: line) else { return }
            line.apply(to: renderer)
        }

        /// One overlay per mode, so where its lines share a street the street
        /// doesn't darken.
        func updateStationRoutes(on map: MKMapView, routes: [StationRoute], tone: BrandTone) {
            let signature = "\(tone)|" + routes.map(\.shapeId).joined(separator: ";")
            guard signature != stationRoutesSignature else { return }
            stationRoutesSignature = signature

            let byType = Dictionary(grouping: routes, by: \.routeType).sorted { $0.key < $1.key }
            let overlays = byType.map { routeType, routes in
                let overlay = StationRoutesOverlay(routes.map { route in
                    var coordinates = route.coordinates
                    return MKPolyline(coordinates: &coordinates, count: coordinates.count)
                })
                overlay.color = .transitShade(.forMode(routeType))
                return overlay
            }
            let old = currentStationRoutes
            currentStationRoutes = overlays
            // the same runloop hop as the line's overlays
            DispatchQueue.main.async {
                map.removeOverlays(old)
                for overlay in overlays {
                    map.addOverlay(overlay, level: .aboveRoads)
                }
            }
        }

        private func coloredLine(_ coords: [CLLocationCoordinate2D], color: UIColor, style: RouteLineStyle) -> ColoredPolyline {
            ColoredPolyline.stroke(coords, color: color, style: style, zoom: routeZoom)
        }

        /// The two strokes that meet at the bus are swapped for ones cut at its new
        /// place, so each keeps its own round end. The arrows only start later.
        private func moveSplit(to split: Int, in coords: [CLLocationCoordinate2D], on map: MKMapView) {
            for (index, old) in currentPolylines.enumerated() {
                switch old.style {
                case .inactive:
                    break
                case .arrows:
                    old.setBoundary(atPoint: split)
                    restyle(old, on: map)
                case .upcoming, .traveled:
                    let new = coloredLine(ColoredPolyline.stretch(of: coords, for: old.style, split: split), color: old.color, style: old.style)
                    currentPolylines[index] = new
                    DispatchQueue.main.async { [self] in
                        guard map.overlays.contains(where: { $0 === old }) else { return }
                        new.continue(old)
                        if let drawing = drawingIn.firstIndex(of: old) {
                            drawingIn[drawing] = new
                        }
                        map.insertOverlay(new, above: old)
                        map.removeOverlay(old)
                    }
                }
            }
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

        // MARK: - Stops

        /// The active trip's stops as small markers. They only change on selection
        /// change, so diff by stopId and skip the no-op rebuilds on vehicle ticks.
        func updateStops(on map: MKMapView, stops: [PlainStopWithTime], color: Color) {
            let stops = MapProbe.options.stops ? stops : []
            let newIds = Set(stops.map(\.stopId))
            let existingIds = Set(currentStops.map(\.stopId))
            guard newIds != existingIds else { return }

            MapProbe.count("Stops added", stops.count)
            MapProbe.count("Stops removed", currentStops.count)
            MapProbe.mark("Replace stops")
            map.removeAnnotations(currentStops)
            stopColor = UIColor(color)
            currentStops = stops.map { StopAnnotation(stop: $0) }
            map.addAnnotations(currentStops)
        }

        /// Keep the open label's minutes live as the bus moves.
        func updateStopMinutes(on map: MKMapView, minutes: [Int: Int]) {
            guard minutes != stopMinutes else { return }
            stopMinutes = minutes
            refreshLabels(on: map)
        }

        private func refreshLabels(on map: MKMapView) {
            for case let stop as StopAnnotation in map.selectedAnnotations {
                (map.view(for: stop) as? RouteStopAnnotationView)?.showLabel(label(for: stop))
            }
        }

        private func label(for stop: StopAnnotation) -> RouteStopLabel {
            RouteStopLabel(name: stop.stop.stopName, minutes: stopMinutes[stop.stopId], color: Color(stopColor)) { [weak self] in
                self?.parent.onRouteStopOpen(stop.stop)
            }
        }

        // MARK: - Stations (global layer)

        /// Store the latest station set + gate, then reconcile. `allowed` is false
        /// while a route is selected (the route draws its own coloured stops).
        /// Camera moves refresh the layer from `regionDidChangeAnimated`, and the
        /// open station from `updateStopSelection`; this only reacts to the data.
        func updateStations(on map: MKMapView, stations: [PlainStop], allowed: Bool) {
            let soloCutoff = VehicleClusterEngine.current.soloBelowMetersPerPoint
            guard allowed != stationsAllowed || stations != latestStations || soloCutoff != stationSoloCutoff else { return }
            latestStations = stations
            stationsAllowed = allowed
            stationSoloCutoff = soloCutoff
            refreshStations(on: map)
        }

        /// The station layer while allowed (a line draws its own stops), diffed
        /// by item so a pan/zoom only touches the markers that actually changed.
        private func refreshStations(on map: MKMapView) {
            applyStations(stationsAllowed ? stationItems(on: map) : [], on: map)
            // once the markers that came in have their views and have settled
            DispatchQueue.main.asyncAfter(deadline: .now() + Self.stationMotion + 0.1) { [weak self, weak map] in
                guard let self, let map else { return }
                placeStationsTip(on: map)
            }
        }

        /// The tip that stations open rides on the station nearest the middle
        /// of the map, with room around it for the bubble.
        private func placeStationsTip(on map: MKMapView) {
            guard stationsAllowed, selectedStopId == nil, tipStation?.hasTip != true, AppTips.mayShowBubble, StationsTip().shouldDisplay else { return }
            let room = map.bounds
                .inset(by: map.safeAreaInsets)
                .inset(by: UIEdgeInsets(top: 130, left: 150, bottom: 40, right: 150))
            let middle = CGPoint(x: room.midX, y: room.midY)
            let nearest = currentStations.values
                .compactMap { $0 as? StationAnnotation }
                .map { (station: $0, point: map.convert($0.coordinate, toPointTo: map)) }
                .filter { room.contains($0.point) }
                .min { hypot($0.point.x - middle.x, $0.point.y - middle.y) < hypot($1.point.x - middle.x, $1.point.y - middle.y) }
            guard let nearest, let view = map.view(for: nearest.station) as? StationAnnotationView else { return }
            view.addTip()
            tipStation = view
        }

        /// Zoomed in past the threshold: the stations in the (padded) visible
        /// rect, those that would touch grouped. Further out: the open one alone.
        private func stationItems(on map: MKMapView) -> [StationItem] {
            guard map.region.span.latitudeDelta < stationZoomThreshold else {
                return latestStations.filter { $0.stopId == selectedStopId }.map(StationItem.station)
            }
            let rect = map.visibleMapRect.insetBy(
                dx: -map.visibleMapRect.size.width * 0.2,
                dy: -map.visibleMapRect.size.height * 0.2
            )
            let nearby = latestStations.filter { rect.contains(MKMapPoint($0.coordinate)) }
            let engine = StationClusterEngine(soloBelowMetersPerPoint: VehicleClusterEngine.current.soloBelowMetersPerPoint)
            return engine.items(
                for: nearby,
                in: map.visibleMapRect,
                zoomScale: map.bounds.width / map.visibleMapRect.size.width,
                keepingSolo: selectedStopId
            )
        }

        /// False once its station left the layer, or was renamed or moved by a refresh.
        private static func isUpToDate(_ annotation: MKAnnotation, for item: StationItem?) -> Bool {
            switch item {
            case let .station(stop): (annotation as? StationAnnotation)?.stop == stop
            case let .cluster(_, _, members): (annotation as? StationClusterAnnotation)?.members == members
            case nil: false
            }
        }

        /// Diff the station layer and animate it the way the buses move: a
        /// station joining a group slides into it and fades, a station leaving
        /// one slides out from where the group stood, groups pop in and shrink
        /// away, and stations crossing the view's edge just fade.
        private func applyStations(_ items: [StationItem], on map: MKMapView) {
            let wanted = Dictionary(items.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })

            // where each station sits now, and where it's headed: its own spot
            // or its group's centre
            var was: [Int: CLLocationCoordinate2D] = [:]
            for annotation in currentStations.values {
                if let group = annotation as? StationClusterAnnotation {
                    for member in group.members {
                        was[member.stopId] = group.coordinate
                    }
                }
            }
            var headed: [Int: CLLocationCoordinate2D] = [:]
            for item in items {
                if case let .cluster(_, coordinate, members) = item {
                    for member in members {
                        headed[member.stopId] = coordinate
                    }
                }
            }

            var leaving: [(MKAnnotation, CLLocationCoordinate2D?)] = []
            for (id, annotation) in currentStations where !Self.isUpToDate(annotation, for: wanted[id]) {
                let destination = (annotation as? StationAnnotation).flatMap { headed[$0.stop.stopId] }
                leaving.append((annotation, destination))
                currentStations.removeValue(forKey: id)
            }
            var arriving: [MKAnnotation] = []
            for (id, item) in wanted where currentStations[id] == nil {
                let annotation: MKAnnotation
                switch item {
                case let .station(stop):
                    // one leaving a group starts where the group stood
                    let station = StationAnnotation(stop: stop)
                    if let origin = was[stop.stopId] {
                        station.coordinate = origin
                    }
                    annotation = station
                case let .cluster(_, coordinate, members):
                    annotation = StationClusterAnnotation(coordinate: coordinate, members: members)
                }
                currentStations[id] = annotation
                arriving.append(annotation)
            }
            guard !leaving.isEmpty || !arriving.isEmpty else { return }

            // off the view-update pass, so the motion animates (see `apply`)
            DispatchQueue.main.async { [weak map] in
                guard let map else { return }
                if !arriving.isEmpty {
                    map.addAnnotations(arriving)
                    // stations leaving a group slide out once their markers
                    // exist: moving one while MapKit makes its view orphans it
                    let sliding = arriving.compactMap { $0 as? StationAnnotation }.filter {
                        $0.coordinate.latitude != $0.stop.coordinate.latitude
                            || $0.coordinate.longitude != $0.stop.coordinate.longitude
                    }
                    if !sliding.isEmpty {
                        DispatchQueue.main.async {
                            UIView.animate(withDuration: Self.stationMotion) {
                                for station in sliding {
                                    station.coordinate = station.stop.coordinate
                                }
                            }
                        }
                    }
                }
                for (annotation, destination) in leaving {
                    let view = map.view(for: annotation)
                    if let group = view as? StationClusterAnnotationView {
                        group.playDisappear()
                        continue
                    }
                    UIView.animate(withDuration: Self.stationMotion) {
                        if let destination, let station = annotation as? StationAnnotation {
                            station.coordinate = destination
                        }
                        view?.alpha = 0
                    }
                }
                if !leaving.isEmpty {
                    DispatchQueue.main.asyncAfter(deadline: .now() + Self.stationMotion) {
                        map.removeAnnotations(leaving.map(\.0))
                    }
                }
            }
        }

        private static let stationMotion: TimeInterval = 0.3

        /// Toggle the active state on the focused pin (route-stop or station). New
        /// pins read `selectedStopId` straight from `viewFor`; this only retints
        /// the ones already on screen when the focus changes.
        func updateStopSelection(on map: MKMapView, selectedStopId: Int?) {
            guard selectedStopId != self.selectedStopId else { return }
            self.selectedStopId = selectedStopId
            // before the layer changes, so one leaving it goes back to grey
            markOpenStop(on: map, animated: true)
            // the open station steps out of its group
            refreshStations(on: map)
        }

        private func markOpenStop(on map: MKMapView, animated: Bool) {
            for annotation in currentStops {
                (map.view(for: annotation) as? StopAnnotationView)?
                    .setActive(annotation.stopId == selectedStopId, animated: animated)
            }
            for annotation in currentStations.values.compactMap({ $0 as? StationAnnotation }) {
                (map.view(for: annotation) as? StopAnnotationView)?
                    .setActive(annotation.stop.stopId == selectedStopId, animated: animated)
            }
        }

        // MARK: - MKMapViewDelegate

        func mapView(_ map: MKMapView, viewFor annotation: MKAnnotation) -> MKAnnotationView? {
            if annotation is MKUserLocation {
                return nil
            }

            if let station = annotation as? StationAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: StationAnnotationView.reuseId, for: station) as? StationAnnotationView
                    ?? StationAnnotationView(annotation: station, reuseIdentifier: StationAnnotationView.reuseId)
                view.configure(color: .secondaryLabel)
                view.setActive(station.stop.stopId == selectedStopId, animated: false)
                // fades in; one leaving a group also slides out (`applyStations`)
                view.alpha = 0
                UIView.animate(withDuration: Self.stationMotion) {
                    view.alpha = 1
                }
                return view
            }

            if let group = annotation as? StationClusterAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: StationClusterAnnotationView.reuseId, for: group) as? StationClusterAnnotationView
                    ?? StationClusterAnnotationView(annotation: group, reuseIdentifier: StationClusterAnnotationView.reuseId)
                view.configure(count: group.members.count)
                view.playAppear()
                return view
            }

            if let stop = annotation as? StopAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: RouteStopAnnotationView.reuseId, for: stop) as? RouteStopAnnotationView
                    ?? RouteStopAnnotationView(annotation: stop, reuseIdentifier: RouteStopAnnotationView.reuseId)
                view.configure(color: stopColor)
                view.setActive(stop.stopId == selectedStopId, animated: false)
                if map.selectedAnnotations.contains(where: { $0 === stop }) {
                    view.showLabel(label(for: stop))
                }
                return view
            }

            if let cluster = annotation as? VehicleClusterAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: ClusterAnnotationView.id, for: annotation) as? ClusterAnnotationView
                    ?? ClusterAnnotationView(annotation: cluster, reuseIdentifier: ClusterAnnotationView.id)
                view.alpha = 1 // reset a recycled view left faded by a dissolve
                view.configure(members: cluster.members, activeTripIds: activeTripIds)
                if appearingClusterIds.remove(cluster.clusterId) != nil {
                    view.playAppear()
                }
                return view
            }

            if let vehicleAnnotation = annotation as? VehicleAnnotation {
                let view = map.dequeueReusableAnnotationView(withIdentifier: VehicleAnnotationView.id, for: annotation) as? VehicleAnnotationView
                    ?? VehicleAnnotationView(annotation: vehicleAnnotation, reuseIdentifier: VehicleAnnotationView.id)
                view.alpha = 1 // reset a recycled view left faded by a merge
                view.configure(vehicle: vehicleAnnotation.vehicle, style: vehiclePinStyle, offDirection: vehicleAnnotation.vehicle.runsOtherDirection(than: activeTripIds))
                view.setSelected(vehicleAnnotation.vehicle.id == selectedId, routeColor: selectionColor, animated: false)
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
            // a route stop keeps its selection while its label is up
            if let stop = view.annotation as? StopAnnotation, let view = view as? RouteStopAnnotationView {
                view.showLabel(label(for: stop))
                return
            }
            map.deselectAnnotation(view.annotation, animated: false)

            if let cluster = view.annotation as? VehicleClusterAnnotation {
                zoomToFit(cluster.members.map(\.coordinate), on: map)
            } else if let annotation = view.annotation as? VehicleAnnotation {
                parent.onVehicleTap(annotation.vehicle)
            } else if let station = view.annotation as? StationAnnotation {
                parent.onStationTap(station.stop)
            } else if let group = view.annotation as? StationClusterAnnotation {
                zoomToFit(group.members.map(\.coordinate), on: map)
            }
        }

        func mapView(_: MKMapView, didDeselect view: MKAnnotationView) {
            (view as? RouteStopAnnotationView)?.hideLabel()
        }

        func mapView(_: MKMapView, rendererFor overlay: MKOverlay) -> MKOverlayRenderer {
            if let polyline = overlay as? ColoredPolyline {
                MapProbe.count("Route renderers")
                return polyline.makeRenderer()
            }
            if let routes = overlay as? StationRoutesOverlay {
                let renderer = MKMultiPolylineRenderer(multiPolyline: routes)
                renderer.strokeColor = routes.color
                renderer.alpha = 0.3
                renderer.lineWidth = 3
                renderer.lineCap = .round
                renderer.lineJoin = .round
                return renderer
            }
            return MKOverlayRenderer(overlay: overlay)
        }

        /// Re-cluster when the camera settles. Debounced so a continuous
        /// pan/zoom gesture recomputes once on idle, not every frame — this is
        /// also the only place the resting region is reported back.
        func mapView(_ map: MKMapView, regionDidChangeAnimated _: Bool) {
            if landingSpan != nil {
                MapProbe.mark("Camera settled")
            }
            landingSpan = nil
            cameraIdleWork?.cancel()
            let work = DispatchWorkItem { [weak self, weak map] in
                guard let self, let map else { return }
                parent.onRegionSettled(map.region)
                recompute(on: map)
                refreshStations(on: map)
            }
            cameraIdleWork = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.18, execute: work)
        }

        func mapViewDidChangeVisibleRegion(_ map: MKMapView) {
            #if DEBUG
                MapScaleProbe.shared.track(map)
            #endif
            zoomRoute(on: map)
        }

        /// The open line, its arrows and their spacing step down together as the map zooms out.
        private func zoomRoute(on map: MKMapView) {
            guard map.bounds.width > 0 else { return }
            let metersPerPoint = MKMetersPerMapPointAtLatitude(map.centerCoordinate.latitude) * map.visibleMapRect.width / map.bounds.width
            let zoom = routeZoom.moved(to: metersPerPoint)
            guard zoom != routeZoom else { return }
            routeZoom = zoom
            for line in currentPolylines + leavingPolylines {
                line.zoom = zoom
                restyle(line, on: map)
            }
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
    let stop: PlainStopWithTime

    var stopId: Int {
        stop.stopId
    }

    init(stop: PlainStopWithTime) {
        self.stop = stop
        super.init()
        coordinate = CLLocationCoordinate2D(latitude: stop.stopLat, longitude: stop.stopLon)
        title = stop.stopName
    }
}

class StopAnnotationView: MKAnnotationView {
    fileprivate let pin = UIView()
    private let icon = UIImageView()
    fileprivate let size: CGFloat = 18
    private let cornerRadius: CGFloat = 5
    private(set) var isSelectedState = false
    private var color: UIColor = .secondaryLabel
    /// The pin's colour while it's the open one; nil keeps its own.
    var activeColor: UIColor? {
        nil
    }

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        // yield to vehicle pins and to each other when crowded so MapKit thins
        // them out as you zoom out
        collisionMode = .circle
        displayPriority = .defaultLow

        // a small rounded-rect chip with the same "lit" card edge (bright top,
        // faint dark bottom) instead of a flat circle
        frame = CGRect(x: 0, y: 0, width: size, height: size)
        pin.frame = bounds
        pin.layer.cornerRadius = cornerRadius
        pin.layer.cornerCurve = .continuous
        DotStyle.applyPinShadow(to: pin)
        pin.layer.shadowPath = DotStyle.shadowPath(pin.bounds, cornerRadius: cornerRadius)
        addSubview(pin)

        // tiny transit glyph centered in the chip
        icon.frame = pin.bounds.insetBy(dx: 3, dy: 3)
        icon.contentMode = .scaleAspectFit
        icon.tintColor = .white
        icon.image = UIImage(
            systemName: RouteStopLabel.glyph,
            withConfiguration: UIImage.SymbolConfiguration(pointSize: 9, weight: .bold)
        )
        pin.addSubview(icon)

        applyRim()
        registerForTraitChanges([UITraitUserInterfaceStyle.self]) { (view: StopAnnotationView, _: UITraitCollection) in
            view.applyRim()
        }
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    private func applyRim() {
        DotStyle.applyLitRim(to: pin, dark: traitCollection.userInterfaceStyle == .dark, cornerRadius: cornerRadius)
    }

    func configure(color: UIColor) {
        self.color = color
        pin.backgroundColor = isSelectedState ? activeColor ?? color : color
    }

    /// The pin's size at rest: larger while it's the open stop. The pin
    /// alone, so what hangs off the marker keeps its size.
    var restingPinTransform: CGAffineTransform {
        isSelectedState ? CGAffineTransform(scaleX: 1.4, y: 1.4) : .identity
    }

    var restingZPriority: MKAnnotationViewZPriority {
        isSelectedState ? .max : .defaultUnselected
    }

    /// Active pin: scales up, takes its `activeColor` and rises above the
    /// others. Idempotent so a recycled view can be reset without animation in
    /// `viewFor`.
    func setActive(_ selected: Bool, animated: Bool = true) {
        isSelectedState = selected
        zPriority = restingZPriority
        let apply = {
            self.pin.transform = self.restingPinTransform
            self.pin.layer.shadowOpacity = selected ? 0.35 : 0.2
            self.pin.backgroundColor = selected ? self.activeColor ?? self.color : self.color
        }
        if animated {
            UIView.animate(
                withDuration: 0.3, delay: 0, options: [.curveEaseInOut, .allowUserInteraction], animations: apply
            )
        } else {
            apply()
        }
    }
}

/// A stop on the open line. Tapped, its pin grows into a `RouteStopLabel`
/// with the circle on the stop, extending to whichever side has room, until
/// the map deselects it.
final class RouteStopAnnotationView: StopAnnotationView {
    static let reuseId = "RouteStop"

    private var label: UIHostingController<RouteStopLabel>?
    /// Which side the label grew to: decided as it comes up, kept through its updates.
    private var flipped = false

    func showLabel(_ content: RouteStopLabel) {
        var content = content
        if let label {
            content.flipped = flipped
            label.rootView = content
            return
        }
        let host = UIHostingController(rootView: content)
        host.sizingOptions = .intrinsicContentSize
        host.safeAreaRegions = []
        host.view.backgroundColor = .clear
        host.view.translatesAutoresizingMaskIntoConstraints = false
        let width = host.sizeThatFits(in: UIView.layoutFittingExpandedSize).width
        flipped = !hasRoom(forWidth: width, onRight: true) && hasRoom(forWidth: width, onRight: false)
        content.flipped = flipped
        host.rootView = content
        addSubview(host.view)
        let inset = RouteStopLabel.circleInset
        NSLayoutConstraint.activate([
            flipped
                ? host.view.trailingAnchor.constraint(equalTo: centerXAnchor, constant: inset)
                : host.view.leadingAnchor.constraint(equalTo: centerXAnchor, constant: -inset),
            host.view.centerYAnchor.constraint(equalTo: centerYAnchor)
        ])
        layoutIfNeeded()
        label = host
        zPriority = .max

        let collapsed = collapsedTransform(of: host.view, flipped: flipped)
        host.view.alpha = 0
        if !UIAccessibility.isReduceMotionEnabled {
            host.view.transform = collapsed
        }
        UIView.animate(
            withDuration: 0.3, delay: 0, usingSpringWithDamping: 0.8, initialSpringVelocity: 0,
            options: [.allowUserInteraction]
        ) {
            host.view.alpha = 1
            host.view.transform = .identity
            self.pin.alpha = 0
            if !UIAccessibility.isReduceMotionEnabled {
                self.pin.transform = CGAffineTransform(scaleX: self.grownScale, y: self.grownScale)
            }
        }
    }

    func hideLabel() {
        guard let host = label else { return }
        label = nil
        zPriority = restingZPriority
        let collapsed = collapsedTransform(of: host.view, flipped: flipped)
        pin.transform = UIAccessibility.isReduceMotionEnabled ? restingPinTransform : CGAffineTransform(scaleX: grownScale, y: grownScale)
        UIView.animate(withDuration: 0.18, delay: 0, options: [.curveEaseIn, .allowUserInteraction]) {
            host.view.alpha = 0
            self.pin.alpha = 1
            if !UIAccessibility.isReduceMotionEnabled {
                host.view.transform = collapsed
                self.pin.transform = self.restingPinTransform
            }
        } completion: { _ in
            host.view.removeFromSuperview()
        }
    }

    /// The pin's scale that matches the capsule's circle.
    private var grownScale: CGFloat {
        RouteStopLabel.circleSize / size
    }

    private func hasRoom(forWidth width: CGFloat, onRight: Bool) -> Bool {
        guard let window else { return true }
        let x = convert(CGPoint(x: bounds.midX, y: bounds.midY), to: window).x
        let inset = RouteStopLabel.circleInset
        let margin = DS.Space.s
        return onRight
            ? x - inset + width <= window.bounds.maxX - margin
            : x + inset - width >= window.bounds.minX + margin
    }

    /// The capsule shrunk to the pin's size around its circle, which sits on the stop.
    private func collapsedTransform(of view: UIView, flipped: Bool) -> CGAffineTransform {
        let scale = size / view.bounds.height
        let dx = (view.bounds.width / 2 - RouteStopLabel.circleInset) * (flipped ? 1 : -1)
        return CGAffineTransform(translationX: dx, y: 0)
            .scaledBy(x: scale, y: scale)
            .translatedBy(x: -dx, y: 0)
    }

    /// The capsule reaches past the marker's bounds and still takes its tap.
    override func point(inside point: CGPoint, with event: UIEvent?) -> Bool {
        if let view = label?.view, view.frame.contains(point) {
            return true
        }
        return super.point(inside: point, with: event)
    }

    override func prepareForReuse() {
        super.prepareForReuse()
        label?.view.removeFromSuperview()
        label = nil
        pin.alpha = 1
    }
}

/// A stop in the global station layer — distinct from `StopAnnotation` (the
/// selected route's stops) so the two never collide and taps can be told apart.
class StationAnnotation: MKPointAnnotation {
    let stop: PlainStop

    init(stop: PlainStop) {
        self.stop = stop
        super.init()
        coordinate = stop.coordinate
        title = stop.stopName
    }
}

/// Reuses the route-stop dot styling (neutral colour) and opens its arrivals on tap.
class StationAnnotationView: StopAnnotationView {
    static let reuseId = "Station"

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        // the cluster engine owns density: never let MapKit collision-hide one
        displayPriority = .required
    }

    /// The open station in brand purple among the grey ones.
    override var activeColor: UIColor? {
        .brandAccent
    }

    private var tip: UIHostingController<AnchoredTipBubble<StationsTip>>?
    private var isTipShown = false

    var hasTip: Bool {
        tip != nil
    }

    /// The one-time tip that stations open, on this one as the example.
    func addTip() {
        guard tip == nil else { return }
        let bubble = AnchoredTipBubble(tip: StationsTip()) { [weak self] isShown in
            guard let self else { return }
            let wentDown = isTipShown && !isShown
            isTipShown = isShown
            if wentDown {
                // after the bubble has faded
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) { [weak self] in self?.removeTip() }
            }
        }
        let host = UIHostingController(rootView: bubble)
        host.sizingOptions = .intrinsicContentSize
        host.safeAreaRegions = []
        host.view.backgroundColor = .clear
        host.view.translatesAutoresizingMaskIntoConstraints = false
        addSubview(host.view)
        NSLayoutConstraint.activate([
            host.view.centerXAnchor.constraint(equalTo: centerXAnchor),
            host.view.bottomAnchor.constraint(equalTo: topAnchor, constant: -2)
        ])
        tip = host
        zPriority = .max
    }

    override func setActive(_ selected: Bool, animated: Bool = true) {
        super.setActive(selected, animated: animated)
        if hasTip {
            zPriority = .max
        }
    }

    /// The tip hangs outside the marker's bounds and still takes its tap.
    override func point(inside point: CGPoint, with event: UIEvent?) -> Bool {
        if isTipShown, let tip = tip?.view, tip.frame.contains(point) {
            return true
        }
        return super.point(inside: point, with: event)
    }

    private func removeTip() {
        guard let tip, !isTipShown else { return }
        tip.view.removeFromSuperview()
        self.tip = nil
        zPriority = restingZPriority
    }

    override func prepareForReuse() {
        super.prepareForReuse()
        isTipShown = false
        removeTip()
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }
}

/// Stations close enough to touch on screen, drawn as one marker until the map
/// zooms in past the cluster cut-off; a tap zooms to them.
class StationClusterAnnotation: MKPointAnnotation {
    let members: [PlainStop]

    init(coordinate: CLLocationCoordinate2D, members: [PlainStop]) {
        self.members = members
        super.init()
        self.coordinate = coordinate
    }
}

/// A station chip widened to hold how many stations it stands for.
class StationClusterAnnotationView: MKAnnotationView, PoppingMarker {
    static let reuseId = "StationCluster"

    private let pin = UIView()
    private let label = UILabel()
    private let height: CGFloat = 20
    private let cornerRadius: CGFloat = 6

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        collisionMode = .circle
        displayPriority = .required
        isAccessibilityElement = true

        pin.backgroundColor = .secondaryLabel
        pin.layer.cornerRadius = cornerRadius
        pin.layer.cornerCurve = .continuous
        DotStyle.applyPinShadow(to: pin)
        addSubview(pin)

        label.textAlignment = .center
        label.textColor = .white
        label.font = DotStyle.roundedFont(size: 11, weight: .heavy)
        pin.addSubview(label)

        registerForTraitChanges([UITraitUserInterfaceStyle.self]) { (view: StationClusterAnnotationView, _: UITraitCollection) in
            view.applyRim()
        }
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    func configure(count: Int) {
        pin.transform = .identity // a recycled view may still be shrunk from leaving
        label.text = "\(count)"
        accessibilityLabel = String(localized: "\(count) stations")
        let width = max(height, label.intrinsicContentSize.width + 12)
        frame = CGRect(x: 0, y: 0, width: width, height: height)
        pin.frame = bounds
        label.frame = pin.bounds
        pin.layer.shadowPath = DotStyle.shadowPath(pin.bounds, cornerRadius: cornerRadius)
        applyRim()
    }

    private func applyRim() {
        DotStyle.applyLitRim(to: pin, dark: traitCollection.userInterfaceStyle == .dark, cornerRadius: cornerRadius)
    }

    var popContent: UIView {
        pin
    }
}

/// How old the selected bus's position is, counting up on its own clock until
/// the next update resets it.
struct PositionAgeBadge: View {
    /// One size whatever it reads, so it stays put as it counts.
    static let size = CGSize(width: 30, height: 17)
    /// How much of the badge lies over the marker's top right corner.
    static let overlap = CGSize(width: 12, height: 8)

    let fixedAt: Date
    let color: Color

    var body: some View {
        TimelineView(.periodic(from: fixedAt, by: 1)) { context in
            PositionAgeLabel(seconds: PositionAge.seconds(since: fixedAt, now: context.date), color: color)
        }
        .accessibilityHidden(true)
    }
}

/// The age badge at one age, which What's New shows frozen.
struct PositionAgeLabel: View {
    let seconds: Int
    let color: Color

    var body: some View {
        Text(verbatim: PositionAge.text(seconds: seconds))
            .font(.system(size: 11, weight: .heavy, design: .rounded))
            .monospacedDigit()
            .contentTransition(.numericText(value: Double(seconds)))
            .animation(.default, value: seconds)
            .foregroundStyle(color)
            .frame(width: PositionAgeBadge.size.width, height: PositionAgeBadge.size.height)
            .background(Color(DotStyle.background), in: Capsule())
            .overlay(Capsule().strokeBorder(.black.opacity(0.14), lineWidth: 0.5))
    }
}

class VehicleAnnotationView: MKAnnotationView {
    static let id = "Vehicle"

    // shared chip; the minimal style is a circle, the detailed style a rounded
    // rect with a mode glyph beside the number. innerFill gives the minimal
    // selected "container in container" look; the icon is detailed-only.
    private let chip = UIView()
    private let innerFill = UIView()
    private let iconView = UIImageView()
    private let label = UILabel()

    private var isSelectedState = false
    /// What the chip is drawn for: a bus that only moved keeps it.
    private var look: Look?
    /// When the bus's position was measured, as the feed sends it; the selected marker counts up from it.
    private var timestamp: String?
    private var ageBadge: UIHostingController<PositionAgeBadge>?
    private var ageTip: UIHostingController<AnchoredTipBubble<PositionAgeTip>>?
    private var isAgeTipShown = false
    static let selectedScale: CGFloat = 1.2

    private struct Look: Equatable {
        let routeType: Int
        let shortName: String
        let style: VehiclePinStyle
        let offDirection: Bool
        let tone: BrandTone
        let isDark: Bool
    }

    private let minimalSize: CGFloat = 36
    private let detailedHeight: CGFloat = 30
    private let detailedRadius: CGFloat = 8

    override init(annotation: MKAnnotation?, reuseIdentifier: String?) {
        super.init(annotation: annotation, reuseIdentifier: reuseIdentifier)
        // we own density via the cluster engine — never let MapKit collision-hide
        // a dot the engine chose to show
        collisionMode = .circle
        displayPriority = .required
        isAccessibilityElement = true

        chip.layer.shadowColor = UIColor.black.cgColor
        chip.layer.shadowOffset = CGSize(width: 0, height: 2)
        chip.layer.shadowRadius = 4
        chip.layer.shadowOpacity = 0.15
        addSubview(chip)

        innerFill.backgroundColor = DotStyle.background
        chip.addSubview(innerFill)

        iconView.contentMode = .scaleAspectFit
        iconView.preferredSymbolConfiguration = UIImage.SymbolConfiguration(pointSize: 12, weight: .bold)
        chip.addSubview(iconView)

        label.textAlignment = .center
        label.font = DotStyle.roundedFont(size: 13, weight: .heavy)
        label.adjustsFontSizeToFitWidth = true
        label.minimumScaleFactor = 0.6
        chip.addSubview(label)

        registerForTraitChanges([UITraitUserInterfaceStyle.self]) { (view: VehicleAnnotationView, _: UITraitCollection) in
            view.applyRim()
            view.applyColors()
        }
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    func configure(vehicle: Vehicle, style: VehiclePinStyle, offDirection: Bool) {
        let look = Look(
            routeType: vehicle.routeType, shortName: vehicle.routeShortName, style: style,
            offDirection: offDirection, tone: BrandTheme.shared.tone,
            isDark: traitCollection.userInterfaceStyle == .dark
        )
        let moved = vehicle.timestamp != timestamp
        timestamp = vehicle.timestamp
        guard look != self.look else {
            if moved {
                updateAgeBadge()
            }
            return
        }
        let drawn = self.look
        self.look = look
        label.text = vehicle.routeShortName
        accessibilityLabel = "\(RouteTypeStyle.label(vehicle.routeType)) \(vehicle.routeShortName)"

        iconView.image = UIImage.forRouteType(look.routeType)
        // the layout and its rim are the costly part: only a new shape pays
        if drawn?.style != look.style || drawn?.shortName != look.shortName {
            layoutChip()
        }
        applyColors()
        updateAgeBadge()
    }

    /// The age badge sits on the selected marker's top right and keeps its own
    /// clock, so its ticking never reaches the map's state.
    private func updateAgeBadge() {
        // only the selected bus has its timestamp parsed
        guard isSelectedState, let look, let fixedAt = timestamp.flatMap(Date.fromISO8601) else {
            ageBadge?.view.removeFromSuperview()
            ageBadge = nil
            ageTip?.view.removeFromSuperview()
            ageTip = nil
            isAgeTipShown = false
            return
        }
        let badge = PositionAgeBadge(fixedAt: fixedAt, color: Color(UIColor.forLine(routeType: look.routeType, shortName: look.shortName)))
        if let ageBadge {
            ageBadge.rootView = badge
            return
        }
        let host = UIHostingController(rootView: badge)
        host.sizingOptions = .intrinsicContentSize
        // unparented, the host would otherwise shift its content under the status bar
        host.safeAreaRegions = []
        host.view.backgroundColor = .clear
        host.view.isUserInteractionEnabled = false
        host.view.translatesAutoresizingMaskIntoConstraints = false
        addSubview(host.view)
        NSLayoutConstraint.activate([
            host.view.leadingAnchor.constraint(equalTo: chip.trailingAnchor, constant: -PositionAgeBadge.overlap.width),
            host.view.bottomAnchor.constraint(equalTo: chip.topAnchor, constant: PositionAgeBadge.overlap.height)
        ])
        ageBadge = host
        addAgeTip()
    }

    /// The one-time tip on what the badge counts rides on the marker, so it
    /// follows the bus as it glides. Under it: a selected bus sits near the
    /// top of the map, with no room above for the bubble.
    private func addAgeTip() {
        if case .invalidated = PositionAgeTip().status {
            return
        }
        let bubble = AnchoredTipBubble(tip: PositionAgeTip(), tail: .top, scale: 1 / Self.selectedScale) { [weak self] in
            self?.isAgeTipShown = $0
        }
        let host = UIHostingController(rootView: bubble)
        host.sizingOptions = .intrinsicContentSize
        host.safeAreaRegions = []
        host.view.backgroundColor = .clear
        host.view.translatesAutoresizingMaskIntoConstraints = false
        addSubview(host.view)
        NSLayoutConstraint.activate([
            host.view.centerXAnchor.constraint(equalTo: centerXAnchor),
            host.view.topAnchor.constraint(equalTo: bottomAnchor, constant: 2)
        ])
        ageTip = host
    }

    /// The tip hangs outside the marker's bounds and still takes its tap.
    override func point(inside point: CGPoint, with event: UIEvent?) -> Bool {
        if isAgeTipShown, let tip = ageTip?.view, tip.frame.contains(point) {
            return true
        }
        return super.point(inside: point, with: event)
    }

    override func prepareForReuse() {
        super.prepareForReuse()
        isSelectedState = false
        transform = .identity
        timestamp = nil
        look = nil
        updateAgeBadge()
    }

    override var accessibilityValue: String? {
        get {
            guard isSelectedState, let fixedAt = timestamp.flatMap(Date.fromISO8601) else { return nil }
            return String(localized: "Position from \(PositionAge.spoken(seconds: PositionAge.seconds(since: fixedAt, now: .now))) ago")
        }
        set { super.accessibilityValue = newValue }
    }

    /// Resize/reshape the chip for the current style (via bounds, not frame — the
    /// view may carry the selected scale transform) and rebuild the lit rim.
    private func layoutChip() {
        guard let look else { return }
        switch look.style {
        case .minimal:
            innerFill.isHidden = false
            iconView.isHidden = true
            setSize(width: minimalSize, height: minimalSize)
            chip.layer.cornerRadius = minimalSize / 2
            chip.layer.cornerCurve = .circular
            innerFill.frame = chip.bounds.insetBy(dx: 3, dy: 3)
            innerFill.layer.cornerRadius = innerFill.bounds.width / 2
            label.frame = chip.bounds
        case .detailed:
            innerFill.isHidden = true
            iconView.isHidden = false
            label.sizeToFit()
            let iconSize: CGFloat = 16
            let hPad: CGFloat = 8
            let gap: CGFloat = 4
            let textW = min(max(label.bounds.width, 12), 48)
            setSize(width: hPad + iconSize + gap + textW + hPad, height: detailedHeight)
            chip.layer.cornerRadius = detailedRadius
            chip.layer.cornerCurve = .continuous
            iconView.frame = CGRect(x: hPad, y: (detailedHeight - iconSize) / 2, width: iconSize, height: iconSize)
            label.frame = CGRect(x: hPad + iconSize + gap, y: 0, width: textW, height: detailedHeight)
        }
        chip.layer.shadowPath = DotStyle.shadowPath(chip.bounds, cornerRadius: chip.layer.cornerRadius)
        applyRim()
    }

    private func setSize(width: CGFloat, height: CGFloat) {
        bounds = CGRect(x: 0, y: 0, width: width, height: height)
        chip.frame = bounds
        centerOffset = CGPoint(x: 0, y: -height / 2)
    }

    private func applyRim() {
        guard let look else { return }
        DotStyle.applyLitRim(
            to: chip,
            dark: traitCollection.userInterfaceStyle == .dark,
            cornerRadius: look.style == .minimal ? nil : detailedRadius
        )
    }

    /// Fill/text colours for the current selected state: selected = route-colour
    /// chip with white content; unselected = neutral chip with route-colour content,
    /// grayed out when the bus runs the other direction than the one being viewed.
    private func applyColors() {
        guard let look else { return }
        let color = UIColor.forLine(routeType: look.routeType, shortName: look.shortName)
        if isSelectedState {
            chip.backgroundColor = look.style == .minimal ? color.darkened(by: 0.14) : color
            innerFill.backgroundColor = color
            label.textColor = .white
            iconView.tintColor = .white
        } else {
            let content = look.offDirection ? DotStyle.offDirectionContent : color
            chip.backgroundColor = DotStyle.background
            innerFill.backgroundColor = DotStyle.background
            label.textColor = content
            iconView.tintColor = content
        }
    }

    /// `animated` is false for a recycled pin: it must not play its last
    /// bus's deselection as it appears.
    func setSelected(_ selected: Bool, routeColor _: Color?, animated: Bool = true) {
        // the selected marker draws above clusters and every other marker, under only the open stop and what hangs off a stop
        zPriority = selected ? .selectedVehicle : .defaultUnselected
        guard selected != isSelectedState else { return }
        isSelectedState = selected
        updateAgeBadge()
        ageBadge?.view.alpha = 0
        let apply = {
            self.applyColors()
            self.transform = selected ? CGAffineTransform(scaleX: Self.selectedScale, y: Self.selectedScale) : .identity
            self.ageBadge?.view.alpha = 1
        }
        if animated {
            UIView.animate(withDuration: 0.2, animations: apply)
        } else {
            apply()
        }
    }
}

/// A group marker that pops in as its members slide together and shrinks away
/// as they leave. It scales its content, not the annotation view, whose
/// `centerOffset` would make it grow from an off-centre point.
protocol PoppingMarker: UIView {
    var popContent: UIView { get }
}

extension PoppingMarker {
    func playAppear() {
        alpha = 0
        popContent.transform = CGAffineTransform(scaleX: 0.5, y: 0.5)
        UIView.animate(withDuration: 0.26, delay: 0, options: [.curveEaseOut]) {
            self.alpha = 1
            self.popContent.transform = .identity
        }
    }

    func playDisappear() {
        UIView.animate(withDuration: 0.2, delay: 0, options: [.curveEaseIn]) {
            self.alpha = 0
            self.popContent.transform = CGAffineTransform(scaleX: 0.5, y: 0.5)
        }
    }
}

class ClusterAnnotationView: MKAnnotationView, PoppingMarker {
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

        registerForTraitChanges([UITraitUserInterfaceStyle.self]) { (view: ClusterAnnotationView, _: UITraitCollection) in
            let dark = view.traitCollection.userInterfaceStyle == .dark
            view.bubbleViews.forEach { DotStyle.applyLitRim(to: $0, dark: dark) }
        }
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError()
    }

    /// Grayed per bubble, so direction survives stacking in a mixed cluster.
    private var activeTripIds: Set<String> = []
    /// What the bubbles were last drawn for: buses that only moved keep them.
    private var look: [Bubble] = []

    private struct Bubble: Equatable {
        let routeType: Int
        let shortName: String
        let offDirection: Bool
        let tone: BrandTone
        let isDark: Bool
    }

    func configure(members: [Vehicle], activeTripIds: Set<String>) {
        self.activeTripIds = activeTripIds
        containerView.transform = .identity // clear any leftover appear/disappear scale before laying out
        let tone = BrandTheme.shared.tone
        let isDark = traitCollection.userInterfaceStyle == .dark
        let look = members.map {
            Bubble(
                routeType: $0.routeType, shortName: $0.routeShortName,
                offDirection: $0.runsOtherDirection(than: activeTripIds), tone: tone, isDark: isDark
            )
        }
        guard look != self.look else { return }
        self.look = look
        bubbleViews.forEach { $0.removeFromSuperview() }
        bubbleViews.removeAll()
        countLabel.removeFromSuperview()

        let count = members.count
        accessibilityLabel = String(localized: "\(count) vehicles")

        switch count {
        case 2: configureTwoVehicles(members)
        case 3: configureThreeVehicles(members)
        default: configureGrid(members, total: count)
        }
    }

    var popContent: UIView {
        containerView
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
        bubble.layer.shadowPath = DotStyle.shadowPath(bubble.bounds, cornerRadius: size / 2)
        DotStyle.applyLitRim(to: bubble, dark: traitCollection.userInterfaceStyle == .dark)

        let label = UILabel(frame: bubble.bounds)
        label.textAlignment = .center
        label.font = DotStyle.roundedFont(size: size * 0.42, weight: .heavy)
        label.textColor = vehicle.runsOtherDirection(than: activeTripIds)
            ? DotStyle.offDirectionContent
            : routeColor(for: vehicle)
        label.text = vehicle.routeShortName
        bubble.addSubview(label)

        return bubble
    }

    private func routeColor(for vehicle: Vehicle) -> UIColor {
        UIColor.forLine(routeType: vehicle.routeType, shortName: vehicle.routeShortName)
    }
}

enum RouteLineStyle {
    case upcoming // ahead of the bus: full
    case traveled // behind the bus: a touch dimmer
    case inactive // opposite direction: thinner, dimmer
    case arrows // the upcoming part's direction arrows

    func lineWidth(at zoom: RouteLineZoom) -> CGFloat {
        switch self {
        case .upcoming: zoom.upcomingWidth
        case .traveled: zoom.traveledWidth
        case .inactive: zoom.inactiveWidth
        case .arrows: 0
        }
    }
}

/// A station's lines of one mode, drawn as one faint stroke.
class StationRoutesOverlay: MKMultiPolyline {
    var color: UIColor = .systemPurple
}

/// One stroke of the open line. Traveled and upcoming each cover their side of
/// the bus, cut there, because MapKit leaves a trimmed stroke's end square and
/// trims by length, which lands off the bus when zoomed out. The arrows span
/// the whole shape and start at `boundaryPoint`.
class ColoredPolyline: MKPolyline {
    var color: UIColor = .systemBlue
    var style: RouteLineStyle = .upcoming
    /// The point the bus is at, where the arrows start.
    private(set) var boundaryPoint = 0
    /// How far the stroke is drawn from the bus, as a share of its length.
    private(set) var reach: CGFloat = 1
    var opacity: CGFloat = 1
    var zoom = RouteLineZoom.street
    /// A line leaving the map fades from whatever it had drawn.
    var fade: CGFloat = 1
    private(set) lazy var length: Double = {
        let points = UnsafeBufferPointer(start: points(), count: pointCount)
        return zip(points, points.dropFirst()).reduce(0) { $0 + hypot($1.1.x - $1.0.x, $1.1.y - $1.0.y) }
    }()

    /// A bus at either end, or none, leaves the whole line upcoming.
    func setBoundary(atPoint index: Int) {
        boundaryPoint = Self.boundary(at: index, of: pointCount)
    }

    static func boundary(at index: Int, of pointCount: Int) -> Int {
        index > 0 && index < pointCount - 1 ? index : 0
    }

    static func stroke(_ coords: [CLLocationCoordinate2D], color: UIColor, style: RouteLineStyle, zoom: RouteLineZoom) -> ColoredPolyline {
        var points = coords
        let line = ColoredPolyline(coordinates: &points, count: points.count)
        line.color = color
        line.style = style
        line.zoom = zoom
        return line
    }

    /// The open direction cut at the bus, `split` points in: traveled, upcoming, then its arrows.
    static func openLine(
        _ coords: [CLLocationCoordinate2D], color: UIColor, split: Int, zoom: RouteLineZoom, arrows: Bool = true
    ) -> [ColoredPolyline] {
        let styles: [RouteLineStyle] = arrows ? [.traveled, .upcoming, .arrows] : [.traveled, .upcoming]
        return styles.map { style in
            let line = stroke(stretch(of: coords, for: style, split: split), color: color, style: style, zoom: zoom)
            if style == .arrows {
                line.setBoundary(atPoint: split)
            }
            return line
        }
    }

    /// The part of the active direction a stroke covers: up to the bus, or on from it.
    static func stretch(of coords: [CLLocationCoordinate2D], for style: RouteLineStyle, split: Int) -> [CLLocationCoordinate2D] {
        let boundary = boundary(at: split, of: coords.count)
        return switch style {
        case .traveled: Array(coords[...boundary])
        case .upcoming: Array(coords[boundary...])
        case .inactive, .arrows: coords
        }
    }

    func makeRenderer() -> MKOverlayRenderer {
        guard style != .arrows else {
            let arrows = RouteArrowsRenderer(polyline: self)
            apply(to: arrows)
            return arrows
        }
        let renderer = MKPolylineRenderer(polyline: self)
        renderer.lineCap = .round
        renderer.lineJoin = .round
        apply(to: renderer)
        return renderer
    }

    /// The strokes grow out from the bus across the visible map while the
    /// other direction fades in. The arrows appear as the strokes fill the
    /// screen: half way for a line growing both ways from its bus, at the end
    /// for one growing from its first stop. They appear in one step: they are
    /// drawn into tiles, and every opacity step would draw all of them again.
    func setDrawIn(_ progress: CGFloat, across visibleSpan: Double) {
        let growing = 0.75
        let grown = min(1, progress / growing)
        let arrowsStart = (boundaryPoint > 0 ? 0.5 : 1) * growing
        switch style {
        case .upcoming, .traveled: reach = grown < 1 ? grown * visibleSpan / max(length, 1) : 1
        case .inactive: opacity = grown
        case .arrows: opacity = progress >= arrowsStart ? 1 : 0
        }
    }

    /// A stroke replacing `old` when the bus moves picks up where it was.
    func `continue`(_ old: ColoredPolyline) {
        reach = old.reach
        opacity = old.opacity
        fade = old.fade
    }

    func apply(to renderer: MKOverlayRenderer) {
        let line = renderer as? MKPolylineRenderer
        line?.lineWidth = style.lineWidth(at: zoom)
        switch style {
        case .upcoming:
            line?.strokeColor = color
            line?.strokeEnd = min(1, reach)
            // a stroke of no length would still draw its round cap
            renderer.alpha = reach > 0 ? opacity * fade : 0
        case .traveled:
            line?.strokeColor = color.withAlphaComponent(0.8)
            line?.strokeStart = max(0, 1 - reach)
            // a bus at the line's start has nothing behind it
            renderer.alpha = pointCount > 1 && reach > 0 ? opacity * fade : 0
        case .inactive:
            line?.strokeColor = color.withAlphaComponent(0.4)
            renderer.alpha = opacity * fade
        case .arrows:
            renderer.alpha = opacity * fade
            // drawn into tiles, so only a changed look has them drawn again
            let look = RouteArrowsRenderer.Look(startPoint: boundaryPoint, zoom: zoom)
            guard let arrows = renderer as? RouteArrowsRenderer, arrows.look != look else { return }
            arrows.look = look
            arrows.setNeedsDisplay()
        }
    }
}

enum RouteMotion {
    case none, drawIn, fadeOut
}

/// Runs a 0 to 1 progress on the display's frames.
final class FrameAnimation: NSObject {
    private let duration: CFTimeInterval
    private let step: (CGFloat) -> Void
    private let finish: () -> Void
    private var link: CADisplayLink?
    private var elapsed: CFTimeInterval = 0
    private var lastShown: CFTimeInterval?

    init(duration: CFTimeInterval, step: @escaping (CGFloat) -> Void, finish: @escaping () -> Void) {
        self.duration = duration
        self.step = step
        self.finish = finish
    }

    func start() {
        link = CADisplayLink(target: self, selector: #selector(tick))
        link?.add(to: .main, forMode: .common)
    }

    func cancel() {
        link?.invalidate()
        link = nil
    }

    /// A frame held up on the main thread moves it on by two frames at most:
    /// a stall pauses the animation instead of making it jump ahead.
    @objc private func tick(_ link: CADisplayLink) {
        let frame = link.targetTimestamp - link.timestamp
        elapsed += min(link.targetTimestamp - (lastShown ?? link.timestamp), 2 * frame)
        lastShown = link.targetTimestamp
        let progress = min(1, elapsed / duration)
        step(progress)
        guard progress >= 1 else { return }
        cancel()
        // finishing may drop the last reference to this animation
        let finish = finish
        finish()
    }
}

/// White chevrons stamped along the upcoming part of the line, each pointing in the
/// travel direction. Sized and spaced in screen points ÷ zoomScale so they stay
/// constant as you zoom, and spaced from the line's start so they stay put as
/// the bus moves.
final class RouteArrowsRenderer: MKOverlayRenderer {
    struct Look: Equatable {
        /// The line's point the arrows begin at.
        var startPoint = 0
        var zoom = RouteLineZoom.street
    }

    /// Set once in `init`; only `look` changes while MapKit draws.
    private var points: [CGPoint] = []
    private let state = OSAllocatedUnfairLock(initialState: Look())

    /// MapKit draws tiles off the main thread.
    var look: Look {
        get { state.withLock { $0 } }
        set { state.withLock { $0 = newValue } }
    }

    init(polyline: MKPolyline) {
        super.init(overlay: polyline)
        let mapPoints = polyline.points()
        points = (0 ..< polyline.pointCount).map { point(for: mapPoints[$0]) }
    }

    override func draw(_ mapRect: MKMapRect, zoomScale: MKZoomScale, in context: CGContext) {
        guard points.count > 1 else { return }
        let look = look
        let spacing = look.zoom.arrowSpacing / zoomScale
        let size = look.zoom.arrowSize / zoomScale
        let tile = rect(for: mapRect).insetBy(dx: -size, dy: -size)
        context.setStrokeColor(UIColor.white.cgColor)
        context.setLineWidth(look.zoom.arrowStroke / zoomScale)
        context.setLineCap(.round)
        context.setLineJoin(.round)

        var sinceLast = spacing * 0.5
        for i in 1 ..< points.count {
            let a = points[i - 1], b = points[i]
            let dx = b.x - a.x, dy = b.y - a.y
            let segment = hypot(dx, dy)
            guard segment > 0 else { continue }
            let ux = dx / segment, uy = dy / segment
            var traveled: CGFloat = 0
            while sinceLast + (segment - traveled) >= spacing {
                traveled += spacing - sinceLast
                sinceLast = 0
                let center = CGPoint(x: a.x + ux * traveled, y: a.y + uy * traveled)
                if i > look.startPoint, tile.contains(center) {
                    strokeChevron(at: center, ux: ux, uy: uy, size: size, in: context)
                }
            }
            sinceLast += segment - traveled
        }
    }

    /// A ">" as tall as `size`, its arms at 45°.
    private func strokeChevron(at c: CGPoint, ux: CGFloat, uy: CGFloat, size: CGFloat, in context: CGContext) {
        let px = -uy, py = ux // perpendicular to the heading
        let half = size / 2
        let backX = c.x - ux * half / 2, backY = c.y - uy * half / 2
        context.move(to: CGPoint(x: backX + px * half, y: backY + py * half))
        context.addLine(to: CGPoint(x: c.x + ux * half / 2, y: c.y + uy * half / 2))
        context.addLine(to: CGPoint(x: backX - px * half, y: backY - py * half))
        context.strokePath()
    }
}

/// Shared dot styling: theme-aware backgrounds + Apple's rounded label font.
enum DotStyle {
    /// white in light mode, Apple-Maps-style dark gray in dark mode
    static let background = UIColor { traits in
        traits.userInterfaceStyle == .dark ? UIColor(white: 0.20, alpha: 1) : .white
    }

    /// the cluster "+N" badge — a dimmer gray in light, a darker gray in dark
    static let countBackground = UIColor { traits in
        traits.userInterfaceStyle == .dark ? UIColor(white: 0.32, alpha: 1) : UIColor(white: 0.56, alpha: 1)
    }

    /// line number/glyph of a bus running the other direction than the one viewed
    static let offDirectionContent = UIColor { traits in
        traits.userInterfaceStyle == .dark ? UIColor(white: 0.48, alpha: 1) : UIColor(white: 0.70, alpha: 1)
    }

    /// A station pin's soft drop shadow.
    static func applyPinShadow(to view: UIView) {
        view.layer.shadowColor = UIColor.black.cgColor
        view.layer.shadowOffset = CGSize(width: 0, height: 1)
        view.layer.shadowRadius = 1.5
        view.layer.shadowOpacity = 0.2
    }

    static func roundedFont(size: CGFloat, weight: UIFont.Weight) -> UIFont {
        let base = UIFont.systemFont(ofSize: size, weight: weight)
        guard let descriptor = base.fontDescriptor.withDesign(.rounded) else { return base }
        return UIFont(descriptor: descriptor, size: size)
    }

    /// A shadow's outline, given up front: without it Core Animation works the
    /// shape out from the pin's pixels on every frame it moves.
    static func shadowPath(_ bounds: CGRect, cornerRadius: CGFloat) -> CGPath {
        UIBezierPath(roundedRect: bounds, cornerRadius: cornerRadius).cgPath
    }

    /// The same "lit" edge as the SwiftUI cards: a thin rim gradient — highlighted
    /// at the top (light from above), faint dark rim at the bottom. Theme-aware;
    /// re-apply on trait changes. `cornerRadius` nil means a circle (radius =
    /// half the width); pass a value for a rounded rect. Drawn once per shape
    /// into an image: a gradient under a mask is composited off screen for
    /// every pin on every frame of a pan.
    @MainActor static func applyLitRim(to view: UIView, dark: Bool, cornerRadius: CGFloat? = nil) {
        let name = "litRim"
        let rim = view.layer.sublayers?.first { $0.name == name } ?? {
            let layer = CALayer()
            layer.name = name
            view.layer.addSublayer(layer)
            return layer
        }()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        let image = rimImage(size: view.bounds.size, dark: dark, cornerRadius: cornerRadius)
        rim.frame = view.bounds
        rim.contentsScale = image?.scale ?? 1
        rim.contents = image?.cgImage
        CATransaction.commit()
    }

    @MainActor private static var rimImages: [String: UIImage] = [:]

    @MainActor private static func rimImage(size: CGSize, dark: Bool, cornerRadius: CGFloat?) -> UIImage? {
        guard size.width > 0, size.height > 0 else { return nil }
        let rect = CGRect(origin: .zero, size: size).insetBy(dx: 0.5, dy: 0.5)
        let radius = cornerRadius ?? rect.width / 2
        let key = "\(size.width)x\(size.height)r\(radius)\(dark)"
        if let cached = rimImages[key] {
            return cached
        }
        let top = dark ? 0.18 : 0.5
        let bottom = dark ? 0.04 : 0.10
        let colors = [
            UIColor.white.withAlphaComponent(top).cgColor,
            UIColor.white.withAlphaComponent(0).cgColor,
            UIColor.black.withAlphaComponent(bottom).cgColor
        ] as CFArray
        let image = UIGraphicsImageRenderer(size: size).image { renderer in
            let context = renderer.cgContext
            context.addPath(UIBezierPath(roundedRect: rect, cornerRadius: radius).cgPath)
            context.setLineWidth(1)
            context.replacePathWithStrokedPath()
            context.clip()
            guard let gradient = CGGradient(colorsSpace: nil, colors: colors, locations: nil) else { return }
            context.drawLinearGradient(
                gradient, start: CGPoint(x: size.width / 2, y: 0), end: CGPoint(x: size.width / 2, y: size.height), options: []
            )
        }
        rimImages[key] = image
        return image
    }
}

private extension UIColor {
    /// Blend toward black by `amount` (0–1) — the dimmed outer-ring shade of the
    /// selected vehicle dot.
    func darkened(by amount: CGFloat) -> UIColor {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        guard getRed(&r, green: &g, blue: &b, alpha: &a) else { return self }
        return UIColor(red: r * (1 - amount), green: g * (1 - amount), blue: b * (1 - amount), alpha: a)
    }
}

private extension Vehicle {
    /// Whether this bus runs the other direction than the one the route sheet is
    /// showing. Never true while the direction is unknown (empty set) or the bus
    /// reports no trip.
    func runsOtherDirection(than activeTripIds: Set<String>) -> Bool {
        guard let tripId, !activeTripIds.isEmpty else { return false }
        return !activeTripIds.contains(tripId)
    }
}

extension MKAnnotationViewZPriority {
    /// Under the open stop and a stop's tip or label, which sit at `.max`, so they never tie with the bus.
    static let selectedVehicle = MKAnnotationViewZPriority(rawValue: MKAnnotationViewZPriority.max.rawValue - 1)
}
