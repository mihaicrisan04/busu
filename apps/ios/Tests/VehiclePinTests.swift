@testable import Busu
import MapKit
import Testing
import UIKit

/// A pin redraws for what it shows and keeps its views for a bus that only moved.
@MainActor
struct VehiclePinTests {
    private func bus(_ id: String = "v1", line: String = "25", type: Int = 3, trip: String = "25_0", latitude: Double = 46.77) -> Vehicle {
        Vehicle(
            _id: id, label: nil, latitude: latitude, longitude: 23.62, timestamp: "2026-12-07T10:00:00Z", speed: nil,
            routeId: 25, tripId: trip, routeShortName: line, routeColor: nil, routeType: type,
            wheelchairAccessible: nil, bikeAccessible: nil
        )
    }

    private func pin() -> VehicleAnnotationView {
        VehicleAnnotationView(annotation: nil, reuseIdentifier: VehicleAnnotationView.id)
    }

    @Test func aRecycledChipTakesTheNewLinesNumberAndGlyph() throws {
        let pin = pin()
        pin.configure(vehicle: bus(line: "25", type: 0), style: .detailed, offDirection: false)
        let label = try #require(pin.firstSubview(of: UILabel.self))
        let icon = try #require(pin.firstSubview(of: UIImageView.self))
        let tram = icon.image

        pin.configure(vehicle: bus(line: "25", type: 3), style: .detailed, offDirection: false)
        #expect(icon.image != tram)

        pin.configure(vehicle: bus(line: "101", type: 3), style: .detailed, offDirection: false)
        #expect(label.text == "101")
        #expect(pin.accessibilityLabel?.hasSuffix("101") == true)
    }

    @Test func aChipGreysWhenItsBusRunsTheOtherWay() throws {
        let pin = pin()
        pin.configure(vehicle: bus(), style: .minimal, offDirection: false)
        let label = try #require(pin.firstSubview(of: UILabel.self))
        let towards = label.textColor

        pin.configure(vehicle: bus(), style: .minimal, offDirection: true)
        let against = label.textColor
        #expect(against != towards)

        pin.configure(vehicle: bus(), style: .minimal, offDirection: false)
        #expect(label.textColor != against)
    }

    @Test func aChipResizesForItsStyle() {
        let pin = pin()
        pin.configure(vehicle: bus(), style: .minimal, offDirection: false)
        let minimal = pin.bounds.size

        pin.configure(vehicle: bus(), style: .detailed, offDirection: false)
        #expect(pin.bounds.size != minimal)
    }

    /// What the map asks of a recycled pin. That the map asks it isn't covered here.
    @Test func aPinDropsItsSelectionAtOnceWhenAskedNotToAnimate() {
        let pin = pin()
        pin.configure(vehicle: bus("v1"), style: .minimal, offDirection: false)
        pin.setSelected(true, routeColor: nil, animated: false)
        #expect(pin.transform != .identity)

        pin.configure(vehicle: bus("v2"), style: .minimal, offDirection: false)
        pin.setSelected(false, routeColor: nil, animated: false)
        #expect(pin.transform == .identity)
        #expect(pin.layer.animationKeys() == nil)
    }

    @Test func aClusterKeepsItsBubblesWhileItsBusesOnlyMove() {
        let cluster = ClusterAnnotationView(annotation: nil, reuseIdentifier: ClusterAnnotationView.id)
        cluster.configure(members: [bus("v1", line: "25"), bus("v2", line: "30")], activeTripIds: [])
        let drawn = cluster.bubbles
        #expect(drawn.count == 2)

        cluster.configure(members: [bus("v1", line: "25", latitude: 46.78), bus("v2", line: "30", latitude: 46.79)], activeTripIds: [])
        #expect(cluster.bubbles.elementsEqual(drawn) { $0 === $1 })
    }

    @Test func aClusterRedrawsForANewLineOrDirection() {
        let cluster = ClusterAnnotationView(annotation: nil, reuseIdentifier: ClusterAnnotationView.id)
        cluster.configure(members: [bus("v1", line: "25"), bus("v2", line: "30")], activeTripIds: [])
        let drawn = cluster.bubbles

        cluster.configure(members: [bus("v1", line: "25"), bus("v2", line: "31")], activeTripIds: [])
        let renumbered = cluster.bubbles
        #expect(!renumbered.elementsEqual(drawn) { $0 === $1 })

        // v2 now runs against the direction being viewed
        cluster.configure(members: [bus("v1", line: "25"), bus("v2", line: "31", trip: "25_1")], activeTripIds: ["25_0"])
        #expect(!cluster.bubbles.elementsEqual(renumbered) { $0 === $1 })
    }
}

private extension ClusterAnnotationView {
    /// The views inside the cluster's container, one per bus plus any count
    /// badge. A rebuilt bubble is a new view.
    var bubbles: [UIView] {
        subviews.flatMap(\.subviews)
    }
}
