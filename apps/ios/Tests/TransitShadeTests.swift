import Testing
@testable import Busu

struct TransitShadeTests {
    @Test(arguments: [
        (11, "25N", TransitShade.deep),
        (3, "54N", .deep),
        (0, "101", .mid),
        (11, "25", .soft),
        (3, "24B", .soft),
        (3, "M26", .soft),
    ])
    func lineShade(routeType: Int, shortName: String, expected: TransitShade) {
        #expect(TransitShade.forLine(routeType: routeType, shortName: shortName) == expected)
    }
}
