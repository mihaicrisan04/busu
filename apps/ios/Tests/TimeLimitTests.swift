@testable import Busu
import Foundation
import Testing

/// A widget reload has to end before iOS kills it, whatever the network does.
struct TimeLimitTests {
    @Test func aValueInTimeIsReturnedWithoutWaitingTheLimitOut() async {
        let took = await ContinuousClock().measure {
            #expect(await withTimeLimit(until: .now + .seconds(30)) { 7 } == 7)
        }
        #expect(took < .seconds(10))
    }

    @Test func aFailureInTimeIsNilWithoutWaitingTheLimitOut() async {
        let took = await ContinuousClock().measure {
            #expect(await withTimeLimit(until: .now + .seconds(30)) { nil as Int? } == nil)
        }
        #expect(took < .seconds(10))
    }

    @Test func aHungOperationIsCancelledAtTheLimit() async {
        let took = await ContinuousClock().measure {
            let late = await withTimeLimit(until: .now + .milliseconds(100)) {
                try? await Task.sleep(for: .seconds(60))
                return 7
            }
            #expect(late == nil)
        }
        #expect(took >= .milliseconds(100) && took < .seconds(30))
    }
}
