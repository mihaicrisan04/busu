import Testing
@testable import Busu

struct StateOverrideTests {
    @Test func noOverrideTouchesNothing() {
        let none = StateOverride()
        #expect(none.forcedStatus == nil)
        #expect(!none.holdsArrivals && !none.hidesArrivals && !none.hidesVehicles && !none.withholdsLines)
    }

    @Test func holdLoadingForcesTheLoadingPill() {
        let hold = StateOverride(holdLoading: true)
        #expect(hold.forcedStatus == .loading)
        #expect(hold.holdsArrivals && hold.hidesVehicles && hold.withholdsLines)
    }

    @Test func forcedStatusWinsOverHoldLoading() {
        #expect(StateOverride(liveStatus: .asleep, holdLoading: true).forcedStatus == .asleep)
    }

    @Test func offlineEmptiesArrivalsAndLines() {
        let offline = StateOverride(liveStatus: .offline)
        #expect(offline.hidesArrivals && offline.withholdsLines && !offline.holdsArrivals)
    }

    @Test func nightKeepsTheLines() {
        let night = StateOverride(liveStatus: .asleep)
        #expect(night.hidesArrivals && night.hidesVehicles && !night.withholdsLines)
    }

    @Test func forceEmptyLeavesLiveStatusAlone() {
        let empty = StateOverride(forceEmpty: true)
        #expect(empty.hidesArrivals && empty.forcedStatus == nil && !empty.hidesVehicles)
    }
}
