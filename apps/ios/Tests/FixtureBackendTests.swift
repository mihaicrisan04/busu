import Combine
import ConvexMobile
import Foundation
import Testing
@testable import Busu

struct FixtureBackendTests {
    private let fixtures = try! Fixtures(json: Data("""
    {
      "actions:getRouteBundle?routeId=14": "line",
      "actions:getRouteBundle?routeId=14&tripId=14_1": "direction",
      "actions:getStopRoutes": "every stop"
    }
    """.utf8))

    @Test func theMostSpecificEntryAnswers() throws {
        let line: String = try fixtures.decode("actions:getRouteBundle", ["routeId": 14.0, "includeShapes": false])
        let direction: String = try fixtures.decode("actions:getRouteBundle", ["routeId": 14.0, "tripId": "14_1"])
        #expect(line == "line")
        #expect(direction == "direction")
    }

    @Test func anEntryWithoutArgsAnswersAnyCall() throws {
        let rows: String = try fixtures.decode("actions:getStopRoutes", ["stopIds": [1.0, 2.0]])
        #expect(rows == "every stop")
    }

    @Test func aCallNothingWasRecordedForFails() {
        #expect(throws: Fixtures.Missing.self) {
            let _: String = try fixtures.decode("actions:getRouteBundle", ["routeId": 15.0])
        }
    }

    /// A backend contract change the fixtures weren't re-recorded for fails here, before any flow runs.
    @Test func theBundledFixturesDecodeAsTheAppReadsThem() async throws {
        let backend = FixtureBackend()
        let routes: [PlainRoute] = try await backend.read("actions:getAllRoutes")
        let stops: [PlainStop] = try await backend.read("actions:getAllStops")
        let day: [PlainSchedule] = try await backend.read("actions:getDaySchedules", with: ["serviceDay": "lv"])
        let timetable: [PlainSchedule] = try await backend.read("actions:getRouteSchedule", with: ["routeShortName": "25"])
        let routeId = try Double(#require(routes.first { $0.routeShortName == "25" }).routeId)
        let line: RouteBundle = try await backend.read("actions:getRouteBundle", with: ["routeId": routeId, "includeShapes": false])
        let other = try #require(line.trips.first { $0.tripId != line.activeTrip?.tripId })
        let back: RouteBundle = try await backend.read("actions:getRouteBundle", with: ["routeId": routeId, "tripId": other.tripId])
        let connections: [PlainStopRoutes] = try await backend.read("actions:getStopRoutes", with: ["stopIds": [1.0]])
        var vehicles = backend.subscribe(to: "queries:liveVehicles", with: [:], yielding: [Vehicle].self).values.makeAsyncIterator()

        #expect(routes.map(\.routeShortName).sorted() == ["101", "24B", "25"])
        #expect(!stops.isEmpty)
        #expect(day.count == 3)
        #expect(Set(timetable.map(\.serviceDay)) == ["lv", "s", "d"])
        #expect(line.trips.count == 2)
        #expect(back.activeTrip?.tripId == other.tripId)
        #expect(!connections.isEmpty)
        #expect(try await vehicles.next()?.count == 3)
    }
}
