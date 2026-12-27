@testable import Busu
import Foundation
import Testing

/// Whatever is wrong with a saved line, it reads as a line never opened.
struct LineCacheTests {
    private let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)

    /// Direction 0 as the backend encodes it, direction 1 as an older one sends its points.
    private func line(routeId: Int = 1) throws -> FullLine {
        func trip(_ direction: Int) -> String {
            #"{"_id":"t\#(direction)","routeId":\#(routeId),"tripId":"\#(routeId)_\#(direction)","tripHeadsign":"H","directionId":\#(direction),"shapeId":"s\#(direction)"}"#
        }
        func stops(_ id: Int) -> String {
            #"[{"_id":"st\#(id)","stopId":\#(id),"stopName":"Piața Unirii","stopLat":46.77,"stopLon":23.59,"sequence":1}]"#
        }
        let route = #"{"_id":"r","routeId":\#(routeId),"agencyId":2,"routeShortName":"25","routeLongName":"A - B","routeType":3}"#
        let point = #"{"_id":"p","shapeId":"s1","shapePtLat":46.77,"shapePtLon":23.59,"shapePtSequence":1}"#
        let shapes = #"[{"tripId":"\#(routeId)_0","directionId":0,"shapeId":"s0","points":[],"polyline":"_trexA_fy~k@owH?"},{"tripId":"\#(routeId)_1","directionId":1,"shapeId":"s1","points":[\#(point)]}]"#
        let bundle = #"{"route":\#(route),"trips":[\#(trip(0)),\#(trip(1))],"activeTrip":\#(trip(0)),"shapes":\#(shapes),"stops":\#(stops(1))}"#
        let json = #"{"bundle":\#(bundle),"directionStops":{"0":\#(stops(1)),"1":\#(stops(2))}}"#
        return try JSONDecoder().decode(FullLine.self, from: Data(json.utf8))
    }

    @Test func aSavedLineComesBackExactly() async throws {
        defer { try? FileManager.default.removeItem(at: directory) }
        let saved = try line()
        #expect(saved.hasEveryPart)
        await LineCache(directory: directory).write(saved)
        let read = await LineCache(directory: directory).read(routeId: 1)
        #expect(read == saved)
        #expect(read?.bundle.shapes.map(\.coordinates.count) == [2, 1])
        #expect(read?.bundle(for: "1_1")?.stops.map(\.stopId) == [2])
        #expect(read?.bundle(for: nil)?.stops.map(\.stopId) == [1])
        #expect(read?.bundle(for: "1_9") == nil)
    }

    @Test func missingCutShortForeignAndPartialFilesReadAsNeverOpened() async throws {
        defer { try? FileManager.default.removeItem(at: directory) }
        let cache = LineCache(directory: directory)
        #expect(await cache.read(routeId: 1) == nil)
        await cache.write(try line())
        let file = directory.appending(path: "1.json")
        let whole = try Data(contentsOf: file)
        let text = String(decoding: whole, as: UTF8.self)

        let broken = [
            Data(), Data("invalid".utf8), whole.prefix(whole.count / 2),
            Data(#"{"version":9}"#.utf8),
            Data(text.replacingOccurrences(of: #""tripHeadsign""#, with: #""headsign""#).utf8),
            Data(text.replacingOccurrences(of: "_trexA_fy", with: "_trex").utf8),
            Data(text.replacingOccurrences(of: #""directionStops":{"#, with: #""directionStops":{"7":[],"#)
                .replacingOccurrences(of: #""1":["#, with: #""8":["#).utf8)
        ]
        for data in broken {
            #expect(data != whole)
            try data.write(to: file)
            #expect(await cache.read(routeId: 1) == nil)
        }
        // another line's file under this name
        await cache.write(try line(routeId: 2))
        try FileManager.default.removeItem(at: file)
        try FileManager.default.copyItem(at: directory.appending(path: "2.json"), to: file)
        #expect(await cache.read(routeId: 1) == nil)

        await cache.write(try line())
        #expect(await cache.read(routeId: 1) == (try line()))
    }
}
