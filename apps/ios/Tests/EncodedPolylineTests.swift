@testable import Busu
import Foundation
import Testing

/// The cases the backend encodes and Android decodes too.
struct EncodedPolylineTests {
    private struct Fixtures: Decodable {
        struct Valid: Decodable {
            let name: String
            let points: [[Double]]
            let polyline: String
        }

        struct Malformed: Decodable {
            let name: String
            let polyline: String
        }

        let valid: [Valid]
        let malformed: [Malformed]
    }

    private final class Anchor {}

    private func fixtures() throws -> Fixtures {
        let url = try #require(Bundle(for: Anchor.self).url(forResource: "polylines", withExtension: "json"))
        return try JSONDecoder().decode(Fixtures.self, from: Data(contentsOf: url))
    }

    @Test func wholeLinesComeBackExactly() throws {
        for line in try fixtures().valid {
            let points = EncodedPolyline.decode(line.polyline)?.map { [$0.latitude, $0.longitude] }
            #expect(points == line.points, "\(line.name)")
        }
    }

    @Test func brokenTextGivesNoLineAtAll() throws {
        for line in try fixtures().malformed {
            #expect(EncodedPolyline.decode(line.polyline) == nil, "\(line.name)")
        }
    }
}
