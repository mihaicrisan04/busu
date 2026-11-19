import CoreLocation
import Foundation
import Testing
@testable import Busu

struct HomeInferenceTests {
    private let calendar = FridayTrigger.clujCalendar
    // two spots well apart in Cluj
    private let home = (lat: 46.770, lon: 23.600)
    private let office = (lat: 46.780, lon: 23.630)

    private func date(_ string: String) -> Date {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd HH:mm"
        formatter.timeZone = FridayTrigger.timeZone
        return formatter.date(from: string)!
    }

    /// Overnight stay at `spot` from `day` 20:00 to next morning 07:30.
    private func night(_ day: String, next: String, at spot: (lat: Double, lon: Double), jitter: Double = 0) -> VisitRecord {
        VisitRecord(
            latitude: spot.lat + jitter,
            longitude: spot.lon + jitter,
            arrival: date("\(day) 20:00"),
            departure: date("\(next) 07:30")
        )
    }

    private func workday(_ day: String) -> VisitRecord {
        VisitRecord(
            latitude: office.lat,
            longitude: office.lon,
            arrival: date("\(day) 09:00"),
            departure: date("\(day) 17:30")
        )
    }

    @Test func commuterPattern() {
        let records = [
            night("2026-07-20", next: "2026-07-21", at: home, jitter: 0.0002),
            night("2026-07-21", next: "2026-07-22", at: home),
            night("2026-07-22", next: "2026-07-23", at: home, jitter: -0.0003),
            workday("2026-07-21"), workday("2026-07-22"), workday("2026-07-23"),
        ]
        let inferred = HomeInferenceService.inferHome(from: records, calendar: calendar)
        #expect(inferred != nil)
        #expect(inferred!.contains(CLLocationCoordinate2D(latitude: home.lat, longitude: home.lon)))
        #expect(!inferred!.contains(CLLocationCoordinate2D(latitude: office.lat, longitude: office.lon)))
    }

    @Test func tooFewNightsIsNil() {
        let records = [
            night("2026-07-20", next: "2026-07-21", at: home),
            night("2026-07-21", next: "2026-07-22", at: home),
        ]
        #expect(HomeInferenceService.inferHome(from: records, calendar: calendar) == nil)
    }

    @Test func twoHomesLowConfidenceIsNil() {
        let records = [
            night("2026-07-20", next: "2026-07-21", at: home),
            night("2026-07-21", next: "2026-07-22", at: home),
            night("2026-07-22", next: "2026-07-23", at: home),
            night("2026-07-23", next: "2026-07-24", at: office),
            night("2026-07-24", next: "2026-07-25", at: office),
            night("2026-07-25", next: "2026-07-26", at: office),
        ]
        #expect(HomeInferenceService.inferHome(from: records, calendar: calendar) == nil)
    }

    @Test func dayOnlyVisitsNeverBecomeHome() {
        let records = [workday("2026-07-21"), workday("2026-07-22"), workday("2026-07-23")]
        #expect(HomeInferenceService.inferHome(from: records, calendar: calendar) == nil)
    }

    @Test func overnightOverlap() {
        let overnight = night("2026-07-20", next: "2026-07-21", at: home)
        // 00:00–06:00 fully inside 20:00→07:30
        #expect(HomeInferenceService.overnightHours(of: overnight, calendar: calendar) == 6)
        #expect(HomeInferenceService.overnightHours(of: workday("2026-07-21"), calendar: calendar) == 0)
        let partial = VisitRecord(
            latitude: home.lat, longitude: home.lon,
            arrival: date("2026-07-21 03:00"), departure: date("2026-07-21 09:00")
        )
        #expect(HomeInferenceService.overnightHours(of: partial, calendar: calendar) == 3)
    }

    /// CLVisit reports `.distantPast` when iOS didn't record the arrival (BUSU-107).
    private func visitWithUnknownArrival(at spot: (lat: Double, lon: Double)) -> VisitRecord {
        VisitRecord(
            latitude: spot.lat, longitude: spot.lon,
            arrival: .distantPast, departure: date("2026-07-24 08:00")
        )
    }

    @Test func unknownEndsScoreNoOvernightHours() {
        let unknownDeparture = VisitRecord(
            latitude: home.lat, longitude: home.lon,
            arrival: date("2026-07-20 20:00"), departure: .distantFuture
        )
        #expect(HomeInferenceService.overnightHours(of: visitWithUnknownArrival(at: home), calendar: calendar) == 0)
        #expect(HomeInferenceService.overnightHours(of: unknownDeparture, calendar: calendar) == 0)
    }

    /// Visits logged before BUSU-107 must still be recognised as incomplete when read back.
    @Test func unknownArrivalStaysIncompleteThroughTheLog() throws {
        let data = try JSONEncoder().encode([visitWithUnknownArrival(at: home)])
        let logged = try JSONDecoder().decode([VisitRecord].self, from: data)
        #expect(logged.first?.isComplete == false)
    }

    @Test func unknownArrivalDoesNotHideHome() {
        let records = [
            night("2026-07-20", next: "2026-07-21", at: home),
            night("2026-07-21", next: "2026-07-22", at: home),
            night("2026-07-22", next: "2026-07-23", at: home),
            visitWithUnknownArrival(at: office),
        ]
        let inferred = HomeInferenceService.inferHome(from: records, calendar: calendar)
        #expect(inferred?.contains(CLLocationCoordinate2D(latitude: home.lat, longitude: home.lon)) == true)
    }

    @Test func emptyLogIsNil() {
        #expect(HomeInferenceService.inferHome(from: [], calendar: calendar) == nil)
    }
}
