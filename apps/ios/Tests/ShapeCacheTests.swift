@testable import Busu
import CoreLocation
import Foundation
import SwiftData
import Testing

struct ShapeCacheTests {
    private let start = CLLocationCoordinate2D(latitude: 46.770014, longitude: 23.599987)
    private let end = CLLocationCoordinate2D(latitude: 46.770021, longitude: 23.599981)
    private let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)

    private func openStore() throws -> ModelContainer {
        try ModelContainer(
            for: LocalShape.self, ShapeCacheMetadata.self, FavoriteRoute.self, LocalRoute.self, LocalSchedule.self,
            configurations: ModelConfiguration(url: directory.appending(path: "default.store"))
        )
    }

    @MainActor @Test func switchingBuildsPreservesFavoritesAndTheOriginalPointCache() async throws {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        do {
            let context = try ModelContext(openStore())
            context.insert(FavoriteRoute(routeId: 7, shortName: "7", routeType: 3))
            context.insert(LocalShape(shapeId: "7_0", sequence: 1, latitude: 46.77, longitude: 23.59))
            context.insert(ShapeCacheMetadata(shapeId: "7_0", pointCount: 1))
            try context.save()
        }

        let folder = directory.appending(path: "geometry")
        do {
            let config = ModelConfiguration(url: directory.appending(path: "default.store"))
            let current = try ModelContainer(for: BusuApp.storeSchema, configurations: [config])
            #expect(try ModelContext(current).fetchCount(FetchDescriptor<FavoriteRoute>()) == 1)
            await ShapeCache(directory: folder).write(routeId: 7, geometry: ["replacement": [start, end]])
        }
        let loaded = await ShapeCache(directory: folder).read(routeId: 7)
        #expect(loaded["replacement"]?.map(\.latitude) == [start.latitude, end.latitude])
        #expect(loaded["replacement"]?.map(\.longitude) == [start.longitude, end.longitude])

        let context = try ModelContext(openStore())
        #expect(try context.fetch(FetchDescriptor<FavoriteRoute>()).map(\.routeId) == [7])
        #expect(try context.fetch(FetchDescriptor<LocalShape>()).map(\.latitude) == [46.77])
        #expect(try context.fetch(FetchDescriptor<ShapeCacheMetadata>()).map(\.shapeId) == ["7_0"])
    }

    @Test func replacedExpiredCorruptAndEvictedFiles() async throws {
        defer { try? FileManager.default.removeItem(at: directory) }
        let cache = ShapeCache(directory: directory)
        await cache.write(routeId: 1, geometry: ["a": [start], "b": [end]])
        #expect(await cache.read(routeId: 1).keys.sorted() == ["a", "b"])
        await cache.write(routeId: 1, geometry: ["c": [end]])
        #expect(await cache.read(routeId: 1).keys.sorted() == ["c"])
        #expect(await cache.read(routeId: 1, now: .now.addingTimeInterval(31 * 86400)).isEmpty)
        let file = directory.appending(path: "1.json")
        let timestamp = Date.now.timeIntervalSinceReferenceDate
        for values in ["[]", "[1,2,3]"] {
            let invalid = #"{"downloadedAt":\#(timestamp),"shapes":{"a":[46,23],"b":\#(values)}}"#
            try Data(invalid.utf8).write(to: file)
            #expect(await cache.read(routeId: 1).isEmpty)
        }
        try Data("invalid".utf8).write(to: file)
        #expect(await cache.read(routeId: 1).isEmpty)
        try FileManager.default.removeItem(at: directory)
        #expect(await cache.read(routeId: 1).isEmpty)
        await cache.write(routeId: 1, geometry: ["c": [end]])
        #expect(await cache.read(routeId: 1).keys.sorted() == ["c"])
    }
}
