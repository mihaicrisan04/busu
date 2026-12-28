@testable import Busu
import Combine
import ConvexMobile
import Foundation
import os
import SwiftData
import Testing

/// Stands in for ConvexMobile's action call: each attempt stays pending until the
/// test answers it, and cancelling the caller doesn't end it, like the FFI.
@MainActor
private final class PendingReads: ConvexReading {
    private(set) var calls: [String] = []
    /// "name=value", call by call.
    private(set) var arguments: [[String]] = []
    /// The arguments of the latest call, encoded as they go over the wire.
    private(set) var lastArguments: [String: String] = [:]
    /// Answered on the spot instead of pending.
    var immediate: [String: Result<String, Error>] = [:]
    private var pending: [(name: String, arguments: [String], continuation: CheckedContinuation<String, Error>)] = []
    /// Stands in for `ConvexService.readDeadline`.
    var deadline = Duration.seconds(5)

    nonisolated func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
        let encoded = args.compactMapValues { try? $0?.convexEncode() }
        await MainActor.run { lastArguments = encoded }
        let deadline = await deadline
        let arguments = args.keys.sorted().map { "\($0)=\((try? args[$0]??.convexEncode()) ?? "null")" }
        return try await ConvexService.retryingDroppedChannel(delays: [.zero, .zero]) {
            let json = try await ConvexService.withDeadline(deadline) { try await self.attempt(name, arguments) }
            return try JSONDecoder().decode(T.self, from: Data(json.utf8))
        }
    }

    private func attempt(_ name: String, _ arguments: [String]) async throws -> String {
        calls.append(name)
        self.arguments.append(arguments)
        if let result = immediate[name] {
            return try result.get()
        }
        return try await withCheckedThrowingContinuation { pending.append((name, arguments, $0)) }
    }

    func count(_ name: String) -> Int {
        calls.filter { $0 == name }.count
    }

    /// Resolves the oldest pending attempt at `name`, for `trip` or for none, waiting for one to start.
    func answer(_ name: String, trip: String? = nil, with result: Result<String, Error>) async {
        func matches(_ call: (name: String, arguments: [String], continuation: CheckedContinuation<String, Error>)) -> Bool {
            call.name == name && call.arguments.first { $0.hasPrefix("tripId=") } == trip.map { "tripId=\"\($0)\"" }
        }
        await until { self.pending.contains(where: matches) }
        let index = pending.firstIndex(where: matches)!
        pending.remove(at: index).continuation.resume(with: result)
    }

    /// How many times a line's route was asked for.
    var lineLoads: Int {
        arguments.filter { $0.contains("includeShapes=true") }.count
    }

    /// Resolves every attempt pending at `name`, so a duplicate call fails the
    /// test instead of hanging it.
    func answerAll(_ name: String, with result: Result<String, Error>) {
        for call in pending where call.name == name {
            call.continuation.resume(with: result)
        }
        pending.removeAll { $0.name == name }
    }
}

private let day: TimeInterval = 24 * 60 * 60

private final class Clock {
    var now = Date(timeIntervalSince1970: 1_800_000_000)
}

private final class Captures {
    var contexts: [String] = []
}

@MainActor
private func until(_ condition: () -> Bool) async {
    for _ in 0 ..< 2000 where !condition() {
        try? await Task.sleep(for: .milliseconds(1))
    }
    #expect(condition())
}

/// The line's load has ended: its connections are the last thing it loads, and
/// `finishLoad` runs in the same main-actor turn that puts them on screen.
@MainActor
private func untilTheLoadEnds(_ map: MapViewModel) async {
    await until { !map.details.isLoading && (!map.details.stopRoutes.isEmpty || map.details.stopRoutesFailed) }
}

private let dropped: Result<String, Error> = .failure(ClientError.InternalError(msg: "channel closed"))
private let lostInFlight: Result<String, Error> = .failure(ClientError.ServerError(msg: "Connection lost while action was in flight"))
private let timedOut: Result<String, Error> = .failure(ClientError.ServerError(msg: "Function execution timed out (maximum duration: 1s)"))

private let stopsJSON = #"[{"_id":"s1","stopId":1,"stopName":"Piața Unirii","stopLat":46.77,"stopLon":23.59}]"#
private let routeJSON = #"{"_id":"r1","routeId":1,"agencyId":2,"routeShortName":"25","routeLongName":"Bucium - Unirii","routeType":3}"#
private let tripJSON = #"{"_id":"t1","routeId":1,"tripId":"1_0","tripHeadsign":"Unirii","directionId":0,"shapeId":"1_0"}"#
private let stopJSON = #"{"_id":"st1","stopId":1,"stopName":"Piața Unirii","stopLat":46.77,"stopLon":23.59,"sequence":1}"#
private let bundleJSON = #"{"route":\#(routeJSON),"trips":[\#(tripJSON)],"activeTrip":\#(tripJSON),"shapes":[],"stops":[\#(stopJSON)]}"#
private let returnTripJSON = #"{"_id":"t2","routeId":1,"tripId":"1_1","tripHeadsign":"Bucium","directionId":1,"shapeId":"1_1"}"#
private let twoWayBundleJSON = #"{"route":\#(routeJSON),"trips":[\#(tripJSON),\#(returnTripJSON)],"activeTrip":\#(tripJSON),"shapes":[],"stops":[\#(stopJSON)]}"#
private let returnStopJSON = #"{"_id":"st2","stopId":2,"stopName":"Bucium","stopLat":46.74,"stopLon":23.62,"sequence":1}"#
private let returnBundleJSON = #"{"route":\#(routeJSON),"trips":[\#(tripJSON),\#(returnTripJSON)],"activeTrip":\#(returnTripJSON),"shapes":[],"stops":[\#(returnStopJSON)]}"#

private func pointJSON(_ shapeId: String) -> String {
    #"{"_id":"p_\#(shapeId)","shapeId":"\#(shapeId)","shapePtLat":46.77,"shapePtLon":23.59,"shapePtSequence":1,"shapeDistTraveled":null}"#
}

/// A bundle whose shape ID changed since the previous download.
private func renamedShapeBundleJSON(points: Bool) -> String {
    let shape = #"{"tripId":"1_0","directionId":0,"shapeId":"1_0b","points":[\#(points ? pointJSON("1_0b") : "")]}"#
    let trip = tripJSON.replacingOccurrences(of: #""shapeId":"1_0""#, with: #""shapeId":"1_0b""#)
    return #"{"route":\#(routeJSON),"trips":[\#(trip)],"activeTrip":\#(trip),"shapes":[\#(shape)],"stops":[\#(stopJSON)]}"#
}

/// Both directions with their points, leading with `direction` and its one stop.
private func lineJSON(latitude: Double, direction: Int, stopId: Int) -> String {
    let shapes = [0, 1].map { direction in
        let points = [pointJSON("1_\(direction)"), pointJSON("1_\(direction)").replacingOccurrences(of: #""shapePtSequence":1"#, with: #""shapePtSequence":2"#)]
            .joined(separator: ",").replacingOccurrences(of: "46.77", with: "\(latitude)")
        return #"{"tripId":"1_\#(direction)","directionId":\#(direction),"shapeId":"1_\#(direction)","points":[\#(points)]}"#
    }.joined(separator: ",")
    let stop = stopJSON.replacingOccurrences(of: #""stopId":1"#, with: #""stopId":\#(stopId)"#)
    return #"{"route":\#(routeJSON),"trips":[\#(tripJSON),\#(returnTripJSON)],"activeTrip":\#(direction == 0 ? tripJSON : returnTripJSON),"shapes":[\#(shapes)],"stops":[\#(stop)]}"#
}

private func scheduleJSON(firstDeparture: String, on day: ServiceDay = .weekday) -> String {
    #"{"_id":"sc1","routeShortName":"1","serviceDay":"\#(day.rawValue)","routeLongName":"A - B","serviceName":"Luni-Vineri","serviceStart":"02.11.2026","inStopName":"A","outStopName":"B","inDepartures":["\#(firstDeparture)"],"outDepartures":["07:45"]}"#
}

private func servedJSON(_ line: String, _ day: String, _ departure: String, syncedAt: Int, terminal: String = "A") -> String {
    #"{"_id":"\#(line)\#(day)","routeShortName":"\#(line)","serviceDay":"\#(day)","routeLongName":"A - B","serviceName":"","serviceStart":"02.11.2026","inStopName":"\#(terminal)","outStopName":"B","inDepartures":["\#(departure)"],"outDepartures":[],"syncedAt":\#(syncedAt).0}"#
}

private func connectionsJSON(routeId: Int) -> String {
    "[[1.0,\(routeId).0]]" // stop 1, served by one line
}

private func route(_ routeId: Int) -> Route {
    Route(local: LocalRoute(routeId: routeId, agencyId: 2, shortName: "\(routeId)", longName: "Line \(routeId)", routeType: 3))
}

@MainActor
struct ConvexRecoveryTests {
    private let reads = PendingReads()
    private let captures = Captures()
    private let clock = Clock()
    private let socket = PassthroughSubject<WebSocketState?, Never>()
    private let path = PassthroughSubject<Bool?, Never>()
    private let repository: TransitDataRepository

    init() throws {
        let schema = Schema([LocalRoute.self, LocalShape.self, ShapeCacheMetadata.self, LocalSchedule.self, FavoriteRoute.self])
        let container = try ModelContainer(
            for: schema,
            configurations: [ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)]
        )
        repository = TransitDataRepository(
            container: container,
            reader: reads,
            socketState: socket.eraseToAnyPublisher(),
            networkPath: path.eraseToAnyPublisher(),
            socketGrace: .milliseconds(300),
            networkGrace: .milliseconds(50)
        ) { [captures] _, context in
            captures.contexts.append(context)
        }
        repository.routeMap = [1: route(1), 2: route(2)] // the lines `connectionsJSON` names
    }

    @Test func reconnectRetriesWhatFailedWhileTheBackendWasDown() async throws {
        repository.watchConnection()
        let launch = Task { await repository.loadAllStops() }
        for _ in 0 ..< 3 {
            await reads.answer("actions:getAllStops", with: dropped)
        }
        await launch.value
        #expect(repository.stopsLoad.state == .failed)

        socket.send(.connecting)
        try await Task.sleep(for: .milliseconds(20))
        #expect(reads.count("actions:getAllStops") == 3)

        socket.send(.connected)
        await reads.answer("actions:getAllStops", with: .success(stopsJSON))
        await until { repository.stopsLoad.state == .loaded }
        #expect(repository.allStops.map(\.stopId) == [1])
        #expect(repository.recoveryToken == 1)

        // a repeated state isn't a reconnect
        socket.send(.connected)
        try await Task.sleep(for: .milliseconds(20))
        #expect(repository.recoveryToken == 1)
    }

    @Test func aReadStuckOnTheDeadSocketIsAskedAgainOnceTheReconnectSettles() async {
        reads.deadline = .milliseconds(50)
        repository.watchConnection()
        // sent while the old socket was silently dead
        let stuck = Task { await repository.loadAllStops() }
        await until { reads.count("actions:getAllStops") == 1 }

        // the reconnect's first pass joins the stuck read, which then times out
        socket.send(.connected)
        await until { reads.count("actions:getAllStops") == 2 } // the second pass asks again
        reads.answerAll("actions:getAllStops", with: .success(stopsJSON))
        await until { repository.stopsLoad.state == .loaded }
        await stuck.value

        #expect(repository.allStops.map(\.stopId) == [1])
        #expect(reads.count("actions:getAllStops") == 2)
        #expect(repository.recoveryToken == 2)
    }

    @Test func losingTheNetworkReadsAsOfflineAfterItsShortGrace() async throws {
        repository.watchNetwork()
        path.send(true)
        path.send(false)
        try await Task.sleep(for: .milliseconds(10))
        #expect(!repository.isOffline)
        await until { repository.isOffline }
    }

    @Test func aBlipShorterThanTheGraceNeverReadsAsOffline() async throws {
        repository.watchNetwork()
        path.send(true)
        path.send(false)
        try await Task.sleep(for: .milliseconds(10))
        path.send(true)
        try await Task.sleep(for: .milliseconds(150))
        #expect(!repository.isOffline)
    }

    @Test func theNetworkComingBackClearsOfflineAndReloadsWhatFailed() async {
        repository.watchNetwork()
        path.send(true)
        path.send(false)
        let load = Task { await repository.loadAllStops() }
        for _ in 0 ..< 3 {
            await reads.answer("actions:getAllStops", with: dropped)
        }
        await load.value
        await until { repository.isOffline }

        // the socket never dropped, so only the network path says it's back
        path.send(true)
        await until { !repository.isOffline }
        await reads.answer("actions:getAllStops", with: .success(stopsJSON))
        reads.answerAll("actions:getAllRoutes", with: .success("[]"))
        await until { repository.stopsLoad.state == .loaded }
    }

    @Test func aBackendOutageWithTheNetworkUpStillWaitsTheSocketGrace() async throws {
        repository.watchConnection()
        repository.watchNetwork()
        path.send(true)
        socket.send(.connected)
        socket.send(.connecting)
        try await Task.sleep(for: .milliseconds(150)) // past the network grace
        #expect(!repository.isOffline)
        await until { repository.isOffline }
        socket.send(.connected)
        await until { !repository.isOffline }
    }

    @Test func droppedChannelRetriesIntoOneResult() async {
        let load = Task { await repository.loadAllStops() }
        await reads.answer("actions:getAllStops", with: dropped)
        await reads.answer("actions:getAllStops", with: .success(stopsJSON))
        await load.value

        #expect(repository.allStops.map(\.stopId) == [1])
        #expect(repository.stopsLoad.state == .loaded)
        #expect(reads.count("actions:getAllStops") == 2)
        #expect(captures.contexts.isEmpty)
    }

    @Test func otherFailuresAreNotRetried() async {
        let load = Task { await repository.loadAllStops() }
        await reads.answer("actions:getAllStops", with: .failure(ClientError.ServerError(msg: "Could not find public function")))
        await load.value

        #expect(repository.stopsLoad.state == .failed)
        #expect(reads.count("actions:getAllStops") == 1)
        #expect(captures.contexts == ["stops.fetchAll"])
    }

    @Test func anUnansweredReadFailsAtTheDeadlineAndRecoversLater() async {
        reads.deadline = .milliseconds(30)
        await repository.loadAllStops()

        #expect(repository.stopsLoad.state == .failed)
        #expect(reads.count("actions:getAllStops") == 1) // a timeout isn't retried into the same backend
        #expect(captures.contexts == ["stops.fetchAll"])

        // the abandoned call answering late changes nothing
        await reads.answer("actions:getAllStops", with: .success(stopsJSON))
        try? await Task.sleep(for: .milliseconds(20))
        #expect(repository.allStops.isEmpty)
        #expect(repository.stopsLoad.state == .failed)

        reads.deadline = .seconds(5)
        let recovery = Task { await repository.recover() }
        await reads.answer("actions:getAllStops", with: .success(stopsJSON))
        reads.answerAll("actions:getAllRoutes", with: .success("[]"))
        await recovery.value
        #expect(repository.stopsLoad.state == .loaded)
        #expect(repository.allStops.map(\.stopId) == [1])
    }

    @Test func droppedChannelIsRecognisedWhateverWrapsIt() {
        #expect(ConvexService.isDroppedChannel(ClientError.InternalError(msg: "channel closed")))
        #expect(ConvexService.isDroppedChannel(ClientError.InternalError(msg: "UniFFI.ClientError.InternalError(msg: \"channel closed\")")))
        #expect(!ConvexService.isDroppedChannel(ClientError.InternalError(msg: "connection refused")))
        #expect(!ConvexService.isDroppedChannel(ClientError.ServerError(msg: "channel closed")))
        #expect(ConvexService.isDroppedChannel(ClientError.ServerError(msg: "Connection lost while action was in flight")))
        #expect(!ConvexService.isDroppedChannel(ClientError.InternalError(msg: "Connection lost while action was in flight")))
        #expect(!ConvexService.isDroppedChannel(ClientError.ServerError(msg: "Authentication changed before the request completed")))
        #expect(!ConvexService.isDroppedChannel(URLError(.notConnectedToInternet)))
    }

    @Test func anActionLostInFlightIsRetried() async {
        let load = Task { await repository.loadAllStops() }
        await reads.answer("actions:getAllStops", with: lostInFlight)
        await reads.answer("actions:getAllStops", with: .success(stopsJSON))
        await load.value

        #expect(repository.stopsLoad.state == .loaded)
        #expect(repository.allStops.map(\.stopId) == [1])
        #expect(reads.count("actions:getAllStops") == 2)
        #expect(captures.contexts.isEmpty)
    }

    @Test func exhaustedRetriesCaptureOnce() async {
        let load = Task { await repository.loadAllStops() }
        for _ in 0 ..< 3 {
            await reads.answer("actions:getAllStops", with: dropped)
        }
        await load.value

        #expect(repository.allStops.isEmpty)
        #expect(repository.stopsLoad.state == .failed)
        #expect(reads.count("actions:getAllStops") == 3)
        #expect(captures.contexts == ["stops.fetchAll"])
    }

    // MARK: - Saved stops

    /// A launch with `json` saved by an earlier one, against the same pending backend.
    /// The stops were downloaded `age` ago by the clock: long enough to refresh, unless a test says otherwise.
    private func relaunch(
        savedStops json: String?, age: TimeInterval = 2 * day, busesFirstLimit: Duration = .zero
    ) throws -> (repository: TransitDataRepository, file: URL) {
        let file = FileManager.default.temporaryDirectory.appending(path: "\(UUID().uuidString).json")
        try json.map { try Data($0.utf8).write(to: file) }
        if json != nil {
            try FileManager.default.setAttributes([.modificationDate: clock.now.addingTimeInterval(-age)], ofItemAtPath: file.path)
        }
        let container = try ModelContainer(for: BusuApp.storeSchema, configurations: [ModelConfiguration(isStoredInMemoryOnly: true)])
        let repository = TransitDataRepository(container: container, reader: reads, busesFirstLimit: busesFirstLimit, stopCache: StopCache(file: file), now: { [clock] in clock.now }) { [captures] _, context in
            captures.contexts.append(context)
        }
        return (repository, file)
    }

    @Test func savedStopsShowBeforeTheRefreshAndOutliveItsFailure() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON)
        defer { try? FileManager.default.removeItem(at: file) }
        let load = Task { await repository.loadAllStops() }
        await until { !repository.allStops.isEmpty }
        #expect(repository.stopsLoad.state == .loading)
        await until { reads.count("actions:getAllStops") == 1 }

        await reads.answer("actions:getAllStops", with: .failure(ClientError.ServerError(msg: "down")))
        await load.value
        #expect(repository.stopsLoad.state == .failed) // so a reconnect asks again
        #expect(repository.stopsById[1]?.stopName == "Piața Unirii")
        #expect(await StopCache(file: file).read().map(\.stopId) == [1])
    }

    @Test func theRefreshOfSavedStopsLetsTheBusesGoFirstButNotForever() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, busesFirstLimit: .milliseconds(300))
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success(stopsJSON)
        let load = Task { await repository.loadAllStops() }
        await until { !repository.allStops.isEmpty }
        #expect(reads.count("actions:getAllStops") == 0)
        await load.value // no bus feed ever answers here
        #expect(reads.count("actions:getAllStops") == 1)
        #expect(repository.stopsLoad.state == .loaded)
    }

    @Test func anEmptyAnswerNeverReplacesTheSavedStops() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON)
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success("[]")
        await repository.loadAllStops()
        #expect(repository.allStops.map(\.stopId) == [1])
        #expect(await StopCache(file: file).read().map(\.stopId) == [1])
        #expect(repository.stopsLoad.state == .failed)
    }

    @Test func aRefreshDropsRemovedStopsAndTakesRenamedOnes() async throws {
        let two = stopsJSON.dropLast() + #",{"_id":"s2","stopId":2,"stopName":"Gara","stopLat":46.78,"stopLon":23.58}]"#
        let (repository, file) = try relaunch(savedStops: String(two))
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success(stopsJSON.replacingOccurrences(of: "Piața Unirii", with: "Unirii Est"))
        await repository.loadAllStops()
        #expect(repository.allStops.map(\.stopName) == ["Unirii Est"])
        #expect(repository.stopsById[2] == nil)
        #expect(await StopCache(file: file).read() == repository.allStops)
    }

    @Test func theSameStopsAgainRedrawNothing() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON)
        defer { try? FileManager.default.removeItem(at: file) }
        let load = Task { await repository.loadAllStops() }
        await until { !repository.allStops.isEmpty }
        let redraws = OSAllocatedUnfairLock(initialState: 0)
        withObservationTracking { _ = repository.allStops } onChange: { redraws.withLock { $0 += 1 } }

        await reads.answer("actions:getAllStops", with: .success(stopsJSON))
        await load.value
        #expect(repository.stopsLoad.state == .loaded)
        #expect(redraws.withLock { $0 } == 0)
    }

    @Test(arguments: [nil, "", "[{\"stopId\":", "{}"])
    func nothingSavedOrACorruptFileFallsBackToTheNetwork(saved: String?) async throws {
        let (repository, file) = try relaunch(savedStops: saved)
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success(stopsJSON)
        await repository.loadAllStops()
        #expect(repository.allStops.map(\.stopId) == [1])
        #expect(await StopCache(file: file).read() == repository.allStops)
    }

    private static let twoStopsJSON = stopsJSON.dropLast() + #",{"_id":"s2","stopId":2,"stopName":"Gara","stopLat":46.78,"stopLon":23.58}]"#

    @Test func aLaunchWithinADayDownloadsNoStops() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, age: day - 1)
        defer { try? FileManager.default.removeItem(at: file) }
        await repository.loadAllStops()
        #expect(repository.allStops.map(\.stopId) == [1])
        #expect(repository.stopsLoad.state == .loaded)
        #expect(reads.count("actions:getAllStops") == 0)
    }

    /// A day old, or stamped by a clock that has since gone back.
    @Test(arguments: [day, -1])
    func oldStopsDownloadAgainAndThenCountAsTodays(age: TimeInterval) async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, age: age)
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success(stopsJSON)
        await repository.loadAllStops()
        #expect(reads.count("actions:getAllStops") == 1)
        #expect(await StopCache(file: file).downloadedAt() == clock.now) // though they were the same
        await repository.loadAllStops()
        #expect(reads.count("actions:getAllStops") == 1)
    }

    @Test func aSessionOpenForDaysDownloadsTheStopsAgainEvenAfterAFailure() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, age: 0)
        defer { try? FileManager.default.removeItem(at: file) }
        await repository.loadAllStops()
        #expect(reads.count("actions:getAllStops") == 0)

        clock.now += day
        reads.immediate["actions:getAllStops"] = .failure(ClientError.ServerError(msg: "down"))
        await repository.loadAllStops()
        #expect(repository.stopsLoad.state == .failed)
        #expect(repository.allStops.map(\.stopId) == [1])

        reads.immediate["actions:getAllStops"] = .success(String(Self.twoStopsJSON))
        await repository.loadAllStops()
        #expect(repository.allStops.map(\.stopId) == [1, 2])
        #expect(await StopCache(file: file).downloadedAt() == clock.now)
    }

    @Test func aStationTheSavedListLacksDownloadsItAtMostHourly() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, age: 60 * 60)
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success(String(Self.twoStopsJSON))
        await repository.refreshStopsIfMissing(1)
        #expect(reads.count("actions:getAllStops") == 0)
        await repository.refreshStopsIfMissing(2)
        #expect(repository.stopsById[2]?.stopName == "Gara")
        await repository.refreshStopsIfMissing(3) // not in the feed either
        #expect(reads.count("actions:getAllStops") == 1)
    }

    @Test func aMissingStationWhoseDownloadFailedArrivesOnTheNextRecovery() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, age: 60 * 60)
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .failure(ClientError.ServerError(msg: "down"))
        await repository.refreshStopsIfMissing(2)
        #expect(repository.allStops.map(\.stopId) == [1])
        reads.immediate["actions:getAllStops"] = .success(String(Self.twoStopsJSON))
        await repository.loadAllStops()
        #expect(repository.stopsById[2] != nil)
    }

    @Test func aSaveThatFailedIsMadeUpForByTheNextDownloadOfTheSameStops() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON)
        // stands in for a full disk
        try FileManager.default.setAttributes([.immutable: true], ofItemAtPath: file.path)
        defer {
            try? FileManager.default.setAttributes([.immutable: false], ofItemAtPath: file.path)
            try? FileManager.default.removeItem(at: file)
        }
        reads.immediate["actions:getAllStops"] = .success(String(Self.twoStopsJSON))
        await repository.loadAllStops()
        #expect(repository.allStops.map(\.stopId) == [1, 2])
        #expect(await StopCache(file: file).read().map(\.stopId) == [1])

        try FileManager.default.setAttributes([.immutable: false], ofItemAtPath: file.path)
        clock.now += day
        await repository.loadAllStops()
        #expect(await StopCache(file: file).read().map(\.stopId) == [1, 2])
        #expect(await StopCache(file: file).downloadedAt() == clock.now)
    }

    @Test func aListThatLostManyStationsIsAskedForAgainAnHourLaterThenTrusted() async throws {
        let (repository, file) = try relaunch(savedStops: String(Self.twoStopsJSON))
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success(stopsJSON)
        for (elapsed, downloads) in [(0, 1), (60 * 60 - 1, 1), (1, 2), (day - 1, 2)] {
            clock.now += elapsed
            await repository.loadAllStops()
            #expect(repository.allStops.map(\.stopId) == [1])
            #expect(reads.count("actions:getAllStops") == downloads)
        }
    }

    @Test func aStationTheFeedNeverHasIsAskedForOnceAnHour() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, age: 60 * 60)
        defer { try? FileManager.default.removeItem(at: file) }
        reads.immediate["actions:getAllStops"] = .success(stopsJSON)
        for _ in 0 ..< 20 {
            await repository.refreshStopsIfMissing(99)
        }
        #expect(reads.count("actions:getAllStops") == 1)
    }

    @Test func anyStationOpenedOnTheMapAsksForAListThatHasIt() async throws {
        let (repository, file) = try relaunch(savedStops: stopsJSON, age: 60 * 60)
        defer { try? FileManager.default.removeItem(at: file) }
        await repository.loadAllStops()
        reads.immediate["actions:getAllStops"] = .success(String(Self.twoStopsJSON))
        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        map.openStation(PlainStop(favorite: FavoriteStation(stopId: 2, name: "Gara"), in: repository.stopsById), from: .favorites)
        await until { repository.stopsById[2] != nil }
    }

    @Test func lateSuccessAfterCancellationWritesNothing() async {
        let lookup = Task { await repository.fetchStopRoutes(stopIds: [1]) }
        await until { reads.count("actions:getStopRouteIds") == 1 }
        lookup.cancel()
        await reads.answer("actions:getStopRouteIds", with: .success(connectionsJSON(routeId: 1)))
        #expect(await lookup.value == nil)

        // nothing was cached, so the next lookup asks again
        let retry = Task { await repository.fetchStopRoutes(stopIds: [1]) }
        await reads.answer("actions:getStopRouteIds", with: .success(connectionsJSON(routeId: 1)))
        #expect(await retry.value?[1]?.map(\.routeId) == [1])
        #expect(captures.contexts.isEmpty)
    }

    @Test func cancelledCallerStopsRetryingAndReportsNothing() async {
        let lookup = Task { await repository.fetchStopRoutes(stopIds: [1]) }
        await until { reads.count("actions:getStopRouteIds") == 1 }
        lookup.cancel()
        await reads.answer("actions:getStopRouteIds", with: dropped)

        #expect(await lookup.value == nil)
        #expect(reads.count("actions:getStopRouteIds") == 1)
        #expect(captures.contexts.isEmpty)
    }

    @Test func launchForegroundAndReconnectCoalesceIntoOneLoad() async throws {
        let launch = Task { await repository.recover() }
        let foreground = Task { await repository.recover() }
        let reconnect = Task { await repository.recover() }
        await until { reads.count("actions:getAllStops") > 0 && reads.count("actions:getAllRoutes") > 0 }
        try await Task.sleep(for: .milliseconds(20)) // room for a duplicate call to show up
        #expect(reads.count("actions:getAllStops") == 1)
        #expect(reads.count("actions:getAllRoutes") == 1)

        reads.answerAll("actions:getAllStops", with: .success(stopsJSON))
        reads.answerAll("actions:getAllRoutes", with: .success("[\(routeJSON)]"))
        for trigger in [launch, foreground, reconnect] {
            await trigger.value
        }
        #expect(repository.routes.map(\.routeId) == [1])
        #expect(repository.recoveryToken == 3)

        // loaded resources aren't fetched again
        await repository.recover()
        #expect(reads.calls.count == 2)
    }

    @Test func selectionChangeDuringRecoveryPublishesNothingStale() async throws {
        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getRouteBundle"] = .success(bundleJSON)
        reads.immediate["actions:getStopRouteIds"] = dropped

        map.openLine(route(1), from: .search)
        await until { map.details.stopRoutesFailed }

        reads.immediate["actions:getStopRouteIds"] = nil
        map.retryFailedLoads()
        await until { reads.count("actions:getStopRouteIds") == 4 }
        map.openLine(route(2), from: .search)
        await until { reads.count("actions:getStopRouteIds") == 5 }

        await reads.answer("actions:getStopRouteIds", with: .success(connectionsJSON(routeId: 1)))
        try await Task.sleep(for: .milliseconds(50))
        #expect(map.details.stopRoutes.isEmpty)

        await reads.answer("actions:getStopRouteIds", with: .success(connectionsJSON(routeId: 2)))
        await until { !map.details.stopRoutes.isEmpty }
        #expect(map.selection?.routeId == 2)
        #expect(map.details.stopRoutes[1]?.map(\.routeId) == [2])
    }

    @Test func anEmptyRouteFeedStaysRetryable() async {
        reads.immediate["actions:getAllRoutes"] = .success("[]")
        await repository.loadRoutes()
        #expect(repository.routesLoad.state == .failed)
        #expect(captures.contexts.isEmpty)

        reads.immediate["actions:getAllRoutes"] = .success("[\(routeJSON)]")
        await repository.loadRoutes()
        #expect(repository.routesLoad.state == .loaded)
        #expect(repository.routes.map(\.routeId) == [1])
    }

    @Test func mapRecoveryRetriesOnlyTheSheetPartsThatFailed() async {
        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .failure(ClientError.ServerError(msg: "Server Error"))
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))

        map.openLine(route(1), from: .search)
        await reads.answer("actions:getRouteBundle", with: .success(twoWayBundleJSON))
        for _ in 0 ..< 3 {
            await reads.answer("actions:getRouteBundle", trip: "1_1", with: dropped) // the other direction
        }
        await untilTheLoadEnds(map)
        #expect(reads.count("actions:getStopRouteIds") == 1)
        #expect(map.details.scheduleFailed)
        #expect(map.details.directionStops[1] == nil)
        #expect(map.details.directionStops[0] != nil)

        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        map.retryFailedLoads()
        await reads.answer("actions:getRouteBundle", with: .success(twoWayBundleJSON))
        await reads.answer("actions:getRouteBundle", trip: "1_1", with: .success(returnBundleJSON))
        await until { map.details.directionStops[1] != nil && !map.details.scheduleFailed }
        await until { reads.count("actions:getStopRouteIds") == 2 }

        // both directions came again together, the loaded one stayed on screen
        #expect(reads.lineLoads == 2)
        #expect(map.details.directionStops[0] != nil)
        #expect(map.details.bundle != nil)
    }

    @Test func aCachedTimetableStaysOnScreenWhileAFailedRefreshIsRetried() async {
        reads.immediate["actions:getRouteSchedule"] = .success("[\(scheduleJSON(firstDeparture: "07:20"))]")
        _ = await repository.fetchRouteSchedule(routeShortName: "1")

        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .failure(ClientError.ServerError(msg: "Server Error"))
        reads.immediate["actions:getRouteBundle"] = .success(bundleJSON)
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))
        map.openLine(route(1), from: .search)
        await untilTheLoadEnds(map)
        #expect(map.details.scheduleFailed)
        #expect(map.details.schedule.map(\.inDepartures) == [["07:20"]])

        reads.immediate["actions:getRouteSchedule"] = .success("[\(scheduleJSON(firstDeparture: "07:25"))]")
        map.retryFailedLoads()
        await until { !map.details.scheduleFailed }
        #expect(map.details.schedule.map(\.inDepartures) == [["07:25"]])
    }

    @Test func aSchedulesRowShowingTheCacheRetriesItsFailedRefresh() async {
        reads.immediate["actions:getRouteSchedule"] = .success("[\(scheduleJSON(firstDeparture: "07:20"))]")
        _ = await repository.fetchRouteSchedule(routeShortName: "1")

        let schedules = SchedulesViewModel()
        schedules.bind(repository: repository)
        reads.immediate["actions:getDaySchedules"] = .success("[]") // no bulk rows: the row goes line by line
        reads.immediate["actions:getRouteSchedule"] = .failure(ClientError.ServerError(msg: "Server Error"))
        await schedules.load(route: route(1))
        #expect(schedules.isLoaded(1))
        let calls = reads.count("actions:getRouteSchedule")

        reads.immediate["actions:getRouteSchedule"] = .success("[\(scheduleJSON(firstDeparture: "07:25"))]")
        await schedules.load(route: route(1))
        #expect(reads.count("actions:getRouteSchedule") == calls + 1)

        // refreshed rows aren't fetched again
        await schedules.load(route: route(1))
        #expect(reads.count("actions:getRouteSchedule") == calls + 1)
    }

    @Test func aSavedTimetableCopyIsPatchedWithWhatChanged() async throws {
        let file = URL.temporaryDirectory.appending(path: "\(UUID()).json")
        defer { try? FileManager.default.removeItem(at: file) }
        let changes = "actions:getChangedSchedules"
        func refresh(full: Bool = false) async -> [String: String]? {
            let rows = await WidgetTimetableSync.currentRows(using: repository, full: full, file: file)
            return rows.map { Dictionary(uniqueKeysWithValues: $0.map { ($0.scheduleKey, $0.inDepartures[0]) }) }
        }
        func answers(_ changed: [String], removed: String = "") {
            reads.immediate[changes] = .success(#"{"changed":[\#(changed.joined(separator: ","))],"removed":[\#(removed)]}"#)
        }

        // no copy: everything, in one call
        answers([
            servedJSON("25", "lv", "05:00", syncedAt: 1),
            servedJSON("25", "s", "06:00", syncedAt: 1),
            servedJSON("M26", "d", "07:00", syncedAt: 2)
        ])
        #expect(await refresh() == ["25:lv": "05:00", "25:s": "06:00", "M26:d": "07:00"])
        #expect(reads.lastArguments["have"] == "[]")
        #expect(reads.count(changes) == 1)

        // a failed refresh leaves the copy as it was
        reads.immediate[changes] = .failure(ClientError.ServerError(msg: "Server Error"))
        #expect(await refresh() == nil)

        answers([servedJSON("25", "lv", "05:10", syncedAt: 3)], removed: #""M26:d""#)
        #expect(await refresh() == ["25:lv": "05:10", "25:s": "06:00"])
        #expect(try askedVersions() == [1: ["25:lv", "25:s"], 2: ["M26:d"]])

        answers([])
        #expect(await refresh() == ["25:lv": "05:10", "25:s": "06:00"])
        #expect(try askedVersions() == [1: ["25:s"], 3: ["25:lv"]])

        // an answer that would leave no timetable at all isn't believed
        answers([], removed: #""25:lv","25:s""#)
        #expect(await refresh() == nil)

        // forced, unreadable or a week old: everything again
        answers([servedJSON("25", "lv", "05:20", syncedAt: 4)])
        #expect(await refresh(full: true) == ["25:lv": "05:20"])
        #expect(reads.lastArguments["have"] == "[]")
        #expect(await SavedTimetables.load(from: file, now: .now + SavedTimetables.maxAge) == nil)
        #expect(await SavedTimetables.load(from: file, now: .now - 60) == nil)
        try Data("{".utf8).write(to: file)
        #expect(await refresh() == ["25:lv": "05:20"])
        #expect(reads.lastArguments["have"] == "[]")
    }

    @Test func aBackendWithoutTheNewFunctionIsAskedForWholeDays() async throws {
        let file = URL.temporaryDirectory.appending(path: "\(UUID()).json")
        defer { try? FileManager.default.removeItem(at: file) }
        let saved = try JSONDecoder().decode([PlainSchedule].self, from: Data("[\(servedJSON("99", "lv", "04:00", syncedAt: 1))]".utf8))
        await SavedTimetables(downloadedAt: .now, rows: saved).save(to: file)
        reads.immediate["actions:getChangedSchedules"] = .failure(ClientError.ServerError(
            msg: "[Request ID: 05d1a31f5a121d25] Server Error\nCould not find public function for 'actions:getChangedSchedules'.\n"
        ))

        reads.immediate["actions:getDaySchedules"] = .failure(ClientError.ServerError(msg: "Server Error"))
        #expect(await WidgetTimetableSync.currentRows(using: repository, full: false, file: file) == nil)
        #expect(await SavedTimetables.load(from: file)?.rows == saved)

        reads.immediate["actions:getDaySchedules"] = .success("[\(servedJSON("25", "lv", "05:00", syncedAt: 2))]")
        let rows = await WidgetTimetableSync.currentRows(using: repository, full: false, file: file)
        #expect(Set(rows?.map(\.scheduleKey) ?? []) == ["25:lv"])
        #expect(reads.count("actions:getDaySchedules") == 6)
        // the first failed day cancels the others, which then may not report
        #expect(Set(captures.contexts) == ["schedules.day"])
    }

    private func askedVersions() throws -> [Double: [String]] {
        struct Group: Decodable {
            let syncedAt: Double
            let keys: [String]
        }
        let have = try JSONDecoder().decode([Group].self, from: Data(reads.lastArguments["have", default: ""].utf8))
        return Dictionary(uniqueKeysWithValues: have.map { ($0.syncedAt, $0.keys) })
    }

    @Test func aPatchedTimetableStillNamesTerminalsAfterTheWeekday() throws {
        let rows = try ["d", "s", "lv"].map { day in
            let json = servedJSON("25", day, "05:00", syncedAt: 1, terminal: "from \(day)")
            return try JSONDecoder().decode(PlainSchedule.self, from: Data(json.utf8))
        }
        let line = WidgetTimetable(rows: rows).line("25")
        #expect(line?.terminals.first?.name == "from lv")
        #expect(line?.terminals.first?.departures.count == 3)
    }

    @Test func bulkSchedulesPublishTogetherAndKeepTheFirstRowPerName() async {
        repository.routes = (1 ... 170).map(route)
        let schedules = SchedulesViewModel()
        schedules.bind(repository: repository)
        let rows = [scheduleJSON(firstDeparture: "07:20"), scheduleJSON(firstDeparture: "07:25")]
        reads.immediate["actions:getDaySchedules"] = .success("[\(rows.joined(separator: ","))]")
        var changes = 0
        let observation = schedules.objectWillChange.sink { changes += 1 }
        defer { observation.cancel() }

        await schedules.loadAll()

        #expect(changes <= 2)
        #expect(schedules.summary(for: 1)?.directions.first?.departures.first?.text == "07:20")
        #expect(schedules.isLoaded(170))
        #expect(schedules.summary(for: 170) == nil)
        await schedules.load(route: route(170))
        #expect(reads.count("actions:getRouteSchedule") == 0)
    }

    @Test func aSchedulesRowWaitsForTheBulkLoadInsteadOfFetchingItsOwn() async {
        reads.immediate["actions:getAllRoutes"] = .success("[\(routeJSON)]")
        await repository.loadRoutes()
        let schedules = SchedulesViewModel()
        schedules.bind(repository: repository)

        let row = Task { await schedules.load(route: route(1)) }
        await reads.answer("actions:getDaySchedules", with: .success("[\(scheduleJSON(firstDeparture: "07:20"))]"))
        await row.value
        #expect(schedules.isLoaded(1))
        #expect(reads.count("actions:getRouteSchedule") == 0)
        #expect(reads.count("actions:getDaySchedules") == 1)
    }

    /// Line 1's timetable saved on the phone, and a Schedules board loading its day.
    private func boardWithASavedLine(on day: ServiceDay = .current) async -> SchedulesViewModel {
        repository.routes = [route(1), route(2)]
        reads.immediate["actions:getRouteSchedule"] = .success("[\(scheduleJSON(firstDeparture: "07:20", on: day))]")
        _ = await repository.fetchRouteSchedule(routeShortName: "1")
        let schedules = SchedulesViewModel()
        schedules.bind(repository: repository)
        return schedules
    }

    private func firstDeparture(_ schedules: SchedulesViewModel) -> String? {
        schedules.summary(for: 1)?.directions.first?.departures.first?.text
    }

    @Test func aSavedTimetableShowsWhileTheDayIsStillLoadingAndOutlivesItsFailure() async {
        let schedules = await boardWithASavedLine()
        let load = Task { await schedules.loadAll() }
        await until { schedules.isLoaded(1) }
        #expect(firstDeparture(schedules) == "07:20")
        #expect(!schedules.isLoaded(2))

        await reads.answer("actions:getDaySchedules", with: timedOut)
        await load.value
        #expect(firstDeparture(schedules) == "07:20")

        // recovery still asks for the current timetables
        let recovery = Task { await schedules.loadAll() }
        await reads.answer("actions:getDaySchedules", with: .success("[\(scheduleJSON(firstDeparture: "07:25"))]"))
        await recovery.value
        #expect(firstDeparture(schedules) == "07:25")
        #expect(schedules.isLoaded(2))
    }

    @Test func aSavedLineMissingFromTheDaysAnswerNoLongerRuns() async {
        let schedules = await boardWithASavedLine()
        let load = Task { await schedules.loadAll() }
        await until { schedules.isLoaded(1) }
        let other = scheduleJSON(firstDeparture: "07:25").replacingOccurrences(of: #""routeShortName":"1""#, with: #""routeShortName":"2""#)
        await reads.answer("actions:getDaySchedules", with: .success("[\(other)]"))
        await load.value
        #expect(schedules.isLoaded(1))
        #expect(schedules.summary(for: 1) == nil)
        #expect(schedules.summary(for: 2) != nil)
    }

    @Test func aSavedLineThatDoesNotRunTodaySaysSoWhileTheDayLoads() async throws {
        let otherDay = try #require(ServiceDay.allCases.first { $0 != .current })
        let schedules = await boardWithASavedLine(on: otherDay)
        let load = Task { await schedules.loadAll() }
        await until { schedules.isLoaded(1) }
        #expect(schedules.summary(for: 1) == nil)
        await reads.answer("actions:getDaySchedules", with: timedOut)
        await load.value
    }

    @Test func savedTimetablesShowOnceTheLinesArriveWhileTheDayIsStillLoading() async {
        let schedules = await boardWithASavedLine()
        repository.routes = []
        let load = Task { await schedules.loadAll() }
        await until { reads.count("actions:getDaySchedules") == 1 }

        repository.routes = [route(1), route(2)]
        let row = Task { await schedules.load(route: route(2)) }
        await until { schedules.isLoaded(1) }
        #expect(firstDeparture(schedules) == "07:20")
        #expect(reads.count("actions:getDaySchedules") == 1)

        await reads.answer("actions:getDaySchedules", with: .success("[\(scheduleJSON(firstDeparture: "07:25"))]"))
        await load.value
        await row.value
        #expect(firstDeparture(schedules) == "07:25")
    }

    @Test func theWidgetRefreshSavesEveryLineForTheAppToo() async {
        reads.immediate["actions:getChangedSchedules"] = .success(#"{"changed":[\#(scheduleJSON(firstDeparture: "07:20"))],"removed":[]}"#)
        await WidgetTimetableSync.refresh(using: repository, force: true)
        #expect(await repository.cachedSchedules().first?.inDepartures == ["07:20"])
    }

    @Test func savingEveryLineKeepsOnesNeverOpenedAndDropsOnesThatAreGone() async throws {
        reads.immediate["actions:getRouteSchedule"] = .success("[\(scheduleJSON(firstDeparture: "07:20"))]")
        _ = await repository.fetchRouteSchedule(routeShortName: "1")

        let other = scheduleJSON(firstDeparture: "07:25").replacingOccurrences(of: #""routeShortName":"1""#, with: #""routeShortName":"2""#)
        await repository.saveSchedules(try JSONDecoder().decode([PlainSchedule].self, from: Data("[\(other)]".utf8)))
        #expect(await repository.cachedRouteSchedule(routeShortName: "2").map(\.inDepartures) == [["07:25"]])
        #expect(await repository.cachedRouteSchedule(routeShortName: "1").isEmpty)
    }

    @Test func anEmptyTimetableReplacesTheCachedOne() async {
        reads.immediate["actions:getRouteSchedule"] = .success("[\(scheduleJSON(firstDeparture: "07:20"))]")
        _ = await repository.fetchRouteSchedule(routeShortName: "1")

        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        #expect(await repository.fetchRouteSchedule(routeShortName: "1")?.isEmpty == true)
        #expect(await repository.cachedRouteSchedule(routeShortName: "1").isEmpty)
    }

    @Test func aSingleDirectionWithANonstandardIDSurvivesAReopen() async throws {
        let json = renamedShapeBundleJSON(points: true)
        let bundle = try JSONDecoder().decode(RouteBundle.self, from: Data(json.utf8))
        let first = repository.resolveAndCacheGeometry(for: bundle, cached: [:])
        #expect(first["1_0b"]?.count == 1)
        let cached = await repository.cachedShapes(routeId: 1)
        #expect(cached.keys.sorted() == ["1_0b"])
        reads.immediate["actions:getRouteBundle"] = .success(renamedShapeBundleJSON(points: false))
        let key = StationRouteKey(routeId: 1, tripId: "1_0", routeType: 3)
        let routes = await StationRouteShapes().routes(for: [key], from: repository)
        #expect(routes.first?.coordinates.first?.latitude == 46.77)
        #expect(reads.count("actions:getRouteBundle") == 1)
    }

    @Test func queuedWritesKeepTheLatestPolylineInSequenceOrder() async throws {
        let json = renamedShapeBundleJSON(points: true)
        let first = try JSONDecoder().decode(RouteBundle.self, from: Data(json.utf8))
        let point = pointJSON("1_0b")
        let later = point.replacingOccurrences(of: "46.77", with: "46.78")
            .replacingOccurrences(of: #""shapePtSequence":1"#, with: #""shapePtSequence":2"#)
        let updated = json.replacingOccurrences(of: point, with: "\(later),\(point)")
        let second = try JSONDecoder().decode(RouteBundle.self, from: Data(updated.utf8))
        _ = repository.resolveAndCacheGeometry(for: first, cached: [:])
        let ready = repository.resolveAndCacheGeometry(for: second, cached: [:])
        #expect(ready["1_0b"]?.map(\.latitude) == [46.77, 46.78])
        let cached = await repository.cachedShapes(routeId: 1)
        #expect(cached["1_0b"]?.map(\.latitude) == [46.77, 46.78])
    }

    @Test func anEncodedLineDrawsAndDrawsAgainFromTheCache() async {
        let line = renamedShapeBundleJSON(points: false)
        let encoded = line.replacingOccurrences(of: #""points":[]"#, with: #""points":[],"polyline":"_trexA_fy~k@owH?""#)
        let key = StationRouteKey(routeId: 1, tripId: "1_0", routeType: 3)
        for answer in [encoded, line] {
            reads.immediate["actions:getRouteBundle"] = .success(answer)
            let routes = await StationRouteShapes().routes(for: [key], from: repository)
            #expect(routes.first?.coordinates.map(\.latitude) == [46.77, 46.775])
        }
        #expect(reads.arguments == [
            ["encodedShapes=true", "includeShapes=true", "includeStops=false", "routeId=1"],
            ["encodedShapes=true", "includeShapes=false", "includeStops=false", "routeId=1"]
        ])
    }

    @Test func anUnreadablePolylineIsAFailedLoad() async {
        let broken = renamedShapeBundleJSON(points: false)
            .replacingOccurrences(of: #""points":[]"#, with: #""points":[],"polyline":"_trex""#)
        reads.immediate["actions:getRouteBundle"] = .success(broken)
        #expect(await repository.fetchRouteBundle(routeId: 1, tripId: nil, includeShapes: true) == nil)
    }

    @Test func aBackendThatCannotEncodeShapesIsAskedForThePoints() async {
        let request = Task { await repository.fetchRouteBundle(routeId: 1, tripId: nil, includeShapes: true) }
        await reads.answer("actions:getRouteBundle", with: .failure(ClientError.ServerError(
            msg: "Server Error\nArgumentValidationError: Object contains extra field `encodedShapes`"
        )))
        await reads.answer("actions:getRouteBundle", with: .success(renamedShapeBundleJSON(points: true)))
        #expect(await request.value?.shapes.first?.coordinates.count == 1)
        #expect(reads.arguments == [
            ["encodedShapes=true", "includeShapes=true", "includeStops=true", "routeId=1"],
            ["includeShapes=true", "routeId=1"]
        ])
    }

    @Test func stationRefreshesChangedIDs() async throws {
        let json = renamedShapeBundleJSON(points: true)
        let old = json.replacingOccurrences(of: "1_0b", with: "old")
        let bundle = try JSONDecoder().decode(RouteBundle.self, from: Data(old.utf8))
        _ = repository.resolveAndCacheGeometry(for: bundle, cached: [:])
        let key = StationRouteKey(routeId: 1, tripId: "1_0", routeType: 3)
        let request = Task { await StationRouteShapes().routes(for: [key], from: repository) }
        await reads.answer("actions:getRouteBundle", with: .success(renamedShapeBundleJSON(points: false)))
        await reads.answer("actions:getRouteBundle", with: .success(json))
        let lines = await request.value
        #expect(lines.map(\.shapeId) == ["1_0b"])
        #expect(await repository.cachedShapes(routeId: 1).keys.sorted() == ["1_0b"])
    }

    @Test func stationDrawsAvailableDirectionsAndRetriesIncompleteGeometry() async {
        let outbound = #"{"tripId":"1_0","directionId":0,"shapeId":"1_0","points":[\#(pointJSON("1_0"))]}"#
        let inbound = #"{"tripId":"1_1","directionId":1,"shapeId":"1_1","points":[]}"#
        let shapes = #""shapes":[\#(outbound),\#(inbound)]"#
        let partial = twoWayBundleJSON.replacingOccurrences(of: #""shapes":[]"#, with: shapes)
        reads.immediate["actions:getRouteBundle"] = .success(partial)
        let lines = StationRouteShapes()
        let keys = Set(["1_0", "1_1"].map { StationRouteKey(routeId: 1, tripId: $0, routeType: 3) })
        let first = await lines.routes(for: keys, from: repository)
        #expect(first.map(\.shapeId) == ["1_0"])
        #expect(await repository.cachedShapes(routeId: 1).isEmpty)
        let full = partial.replacingOccurrences(of: #""points":[]"#, with: #""points":[\#(pointJSON("1_1"))]"#)
        reads.immediate["actions:getRouteBundle"] = .success(full)
        let second = await lines.routes(for: keys, from: repository)
        #expect(second.map(\.shapeId) == ["1_0", "1_1"])
        #expect(await repository.cachedShapes(routeId: 1).count == 2)
    }

    @Test func aLineWhoseBundleFailedAsksAgainByItself() async {
        let map = MapViewModel(retryDelays: [.milliseconds(10), .milliseconds(10)])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))

        map.openLine(route(1), from: .search)
        await reads.answer("actions:getRouteBundle", with: timedOut)
        await reads.answer("actions:getRouteBundle", with: .success(renamedShapeBundleJSON(points: true)))
        await until { map.details.bundle != nil && !map.details.isLoading }
        #expect(map.shownShapes.first?.coordinates.count == 1)
        #expect(map.shownStops.map(\.stopId) == [1])
        #expect(repository.recoveryToken == 0)
    }

    @Test func aLineThatKeepsFailingStopsAskingAndLeavesItToRecovery() async throws {
        let map = MapViewModel(retryDelays: [.milliseconds(10), .milliseconds(10)])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getRouteBundle"] = timedOut

        map.openLine(route(1), from: .search)
        await until { reads.lineLoads == 3 }
        try await Task.sleep(for: .milliseconds(100))
        #expect(reads.lineLoads == 3)

        reads.immediate["actions:getRouteBundle"] = .success(bundleJSON)
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))
        map.retryFailedLoads()
        await until { map.details.bundle != nil }
    }

    @Test func aLineThatFailedAsksAgainWhenItIsBackOnTop() async {
        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))

        map.openLine(route(1), from: .search)
        await reads.answer("actions:getRouteBundle", with: timedOut)
        await until { !map.details.isLoading }

        let station = PlainStop(
            _id: "s1", stopId: 1, stopName: "Piața Unirii", stopDesc: nil,
            stopLat: 46.77, stopLon: 23.59, locationType: nil, stopCode: nil
        )
        map.pushStation(station, from: .line)
        map.pop()
        await reads.answer("actions:getRouteBundle", with: .success(bundleJSON))
        await until { map.details.bundle != nil && !map.details.isLoading }
        #expect(map.shownStops.map(\.stopId) == [1])
    }

    @Test func anotherLineOpenedCancelsTheRetryOfTheOneBefore() async throws {
        let map = MapViewModel(retryDelays: [.milliseconds(1500)])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))

        map.openLine(route(1), from: .search)
        await reads.answer("actions:getRouteBundle", with: timedOut)
        await until { !map.details.isLoading }
        try await Task.sleep(for: .milliseconds(900))
        map.openLine(route(2), from: .search)
        await reads.answer("actions:getRouteBundle", with: timedOut)
        await until { !map.details.isLoading }

        // the first line's retry was due by now, the second line's is not
        try await Task.sleep(for: .milliseconds(900))
        #expect(reads.lineLoads == 2)
    }

    @Test func aLineOpenedOnItsReturnDirectionDrawsThoseStopsOnceTheyLoad() async {
        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))

        map.openLine(route(1), direction: 1, from: .schedules)
        #expect(map.details.direction == 1)
        await reads.answer("actions:getRouteBundle", with: .success(twoWayBundleJSON))
        await until { map.details.bundle != nil }
        // the bundle leads with direction 0: none of its stops are drawn
        #expect(map.details.direction == 1)
        #expect(map.details.stops.isEmpty)
        #expect(map.activeDirectionTripIds == ["1_1"])

        await reads.answer("actions:getRouteBundle", trip: "1_1", with: .success(returnBundleJSON))
        await until { map.details.directionStops[1] != nil }
        #expect(map.details.stops.map(\.stopId) == [2])

        map.selectDirection(0)
        #expect(map.details.stops.map(\.stopId) == [1])
        #expect(map.activeDirectionTripIds == ["1_0"])
    }

    @Test func aLineOpenedWithoutADirectionFollowsItsBundle() async {
        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getRouteBundle"] = .success(bundleJSON)
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))

        map.openLine(route(1), from: .search)
        await until { !map.details.isLoading }
        #expect(map.details.direction == 0)
        #expect(map.details.stops.map(\.stopId) == [1])
    }

    // MARK: - Lines opened before

    /// Line 1 as opened earlier: route and stops of both directions saved.
    private func saveLine(stopId: Int = 1) async {
        reads.immediate["actions:getRouteSchedule"] = .success("[]")
        reads.immediate["actions:getStopRouteIds"] = .success(connectionsJSON(routeId: 1))
        reads.immediate["actions:getStopRoutes"] = .success("[]") // stop 2 has no lines
        let line = await fetchLine(both: lineJSON(latitude: 46.77, direction: 0, stopId: stopId), lineJSON(latitude: 46.77, direction: 1, stopId: 2))
        await repository.save(line!)
    }

    private func fetchLine(both main: String, _ other: String) async -> FullLine? {
        let line = Task { await repository.fetchLine(routeId: 1, tripId: nil) { _ in } }
        await reads.answer("actions:getRouteBundle", with: .success(main))
        await reads.answer("actions:getRouteBundle", trip: "1_1", with: .success(other))
        return await line.value
    }

    private func openLineAgain(_ open: (MapViewModel) -> Void) async -> MapViewModel {
        let map = MapViewModel(retryDelays: [])
        map.bind(to: repository)
        open(map)
        await until { reads.lineLoads == 2 }
        return map
    }

    @Test func aLineOpenedBeforeShowsWithoutTheNetworkAndStaysWhenItFails() async {
        await saveLine()
        let map = await openLineAgain { $0.openLine(route(1), from: .search) }
        #expect(map.shownShapes.map { $0.coordinates.first?.latitude } == [46.77, 46.77])
        #expect(map.shownStops.map(\.stopId) == [1])
        map.selectDirection(1)
        #expect(map.shownStops.map(\.stopId) == [2])

        await reads.answer("actions:getRouteBundle", with: timedOut)
        await untilTheLoadEnds(map)
        #expect(map.details.lineFailed)
        #expect(map.shownShapes.count == 2)
        #expect(map.shownStops.map(\.stopId) == [2])

        // back online it corrects itself, on the direction the rider picked
        map.retryFailedLoads()
        await reads.answer("actions:getRouteBundle", with: .success(lineJSON(latitude: 46.7, direction: 0, stopId: 8)))
        await reads.answer("actions:getRouteBundle", trip: "1_1", with: .success(lineJSON(latitude: 46.7, direction: 1, stopId: 9)))
        await until { !map.details.lineFailed }
        #expect(map.shownStops.map(\.stopId) == [9])
        #expect(map.shownShapes.first(where: \.isActive)?.directionId == 1)
    }

    @Test func aChangedLineReplacesTheSavedOneAllAtOnce() async throws {
        await saveLine()
        let map = await openLineAgain { $0.openLine(route(1), from: .search) }
        await reads.answer("actions:getRouteBundle", with: .success(lineJSON(latitude: 46.7, direction: 0, stopId: 8)))
        try await Task.sleep(for: .milliseconds(50))
        // one direction in: still the old route with the old stops
        #expect(map.shownShapes.first?.coordinates.first?.latitude == 46.77)
        #expect(map.shownStops.map(\.stopId) == [1])

        await reads.answer("actions:getRouteBundle", trip: "1_1", with: .success(lineJSON(latitude: 46.7, direction: 1, stopId: 9)))
        await until { map.shownStops.map(\.stopId) == [8] }
        #expect(map.shownShapes.map { $0.coordinates.first?.latitude } == [46.7, 46.7])
        #expect(map.details.directionStops[1]?.map(\.stopId) == [9])

        // the next opening starts from the new line, and so does a station's route
        await until { !map.details.isLoading }
        #expect(await repository.savedLine(routeId: 1)?.directionStops[0]?.map(\.stopId) == [8])
        #expect(await repository.cachedShapes(routeId: 1)["1_0"]?.first?.latitude == 46.7)
    }

    @Test func aTappedBusShowsItsOwnDirectionOfTheSavedLine() async throws {
        await saveLine()
        let map = await openLineAgain { $0.selectVehicle(bus(tripId: "1_1")) }
        #expect(map.shownStops.map(\.stopId) == [2])
        #expect(map.details.directionStops.keys.sorted() == [1])
        #expect(map.shownShapes.first(where: \.isActive)?.directionId == 1)
    }

    @Test func aBusOnATripTheSavedLineLacksWaitsForTheCurrentLine() async throws {
        await saveLine()
        let map = await openLineAgain { $0.selectVehicle(bus(tripId: "1_5")) }
        #expect(map.details.bundle == nil)
        #expect(map.shownStops.isEmpty)
    }

    @Test func answersFromBeforeAndAfterAChangeAreNeverPutTogether() async {
        let line = Task { await repository.fetchLine(routeId: 1, tripId: nil) { _ in } }
        let renamed = lineJSON(latitude: 46.7, direction: 0, stopId: 8)
        await reads.answer("actions:getRouteBundle", with: .success(renamed))
        let before = lineJSON(latitude: 46.77, direction: 1, stopId: 2).replacingOccurrences(of: "Bucium", with: "Old end")
        await reads.answer("actions:getRouteBundle", trip: "1_1", with: .success(before))
        #expect(await line.value == nil) // stays failed, so it's asked for again
    }

    @Test func aLineMissingItsRouteOrStopsIsNotSaved() async {
        let noRoute = await fetchLine(both: twoWayBundleJSON, returnBundleJSON)
        await repository.save(noRoute!)
        #expect(await repository.savedLine(routeId: 1) == nil)
    }

    @Test func aLinePickedAgainDuringItsRefreshIsFramedAgain() async throws {
        await saveLine()
        let map = await openLineAgain { $0.openLine(route(1), from: .search) }
        #expect(map.shownStops.map(\.stopId) == [1])
        let first = map.cameraMove?.id
        map.openLine(route(1), from: .search)
        await reads.answer("actions:getRouteBundle", with: .success(lineJSON(latitude: 46.77, direction: 0, stopId: 1)))
        await reads.answer("actions:getRouteBundle", trip: "1_1", with: .success(lineJSON(latitude: 46.77, direction: 1, stopId: 2)))
        await until { !map.details.isLoading }
        #expect(first != nil)
        #expect(map.cameraMove?.id != first)
    }

    @Test func anAnswerWithoutTripsKeepsTheSavedLine() async throws {
        await saveLine()
        let map = await openLineAgain { $0.openLine(route(1), from: .search) }
        let empty = #"{"route":\#(routeJSON),"trips":[],"shapes":[],"stops":[]}"#
        await reads.answer("actions:getRouteBundle", with: .success(empty))
        await until { !map.details.isLoading }
        #expect(map.shownStops.map(\.stopId) == [1])
        #expect(map.details.lineFailed)
    }

    private func bus(tripId: String) -> Vehicle {
        Vehicle(
            _id: "v1", label: nil, latitude: 46.77, longitude: 23.59, timestamp: nil,
            routeId: 1, tripId: tripId, routeShortName: "1", routeColor: nil, routeType: 3
        )
    }
}

struct ReadDeadlineTests {
    @Test func aFastCallKeepsItsResultAndError() async throws {
        let value = try await ConvexService.withDeadline(.seconds(5)) { 42 }
        #expect(value == 42)
        await #expect(throws: URLError.self) {
            try await ConvexService.withDeadline(.seconds(5)) { () async throws -> Int in throw URLError(.timedOut) }
        }
    }

    @Test func aCallPastTheDeadlineThrowsAndItsLateAnswerIsDropped() async throws {
        let finished = OSAllocatedUnfairLock(initialState: false)
        let started = ContinuousClock.now
        await #expect(throws: ConvexService.ReadTimedOut.self) {
            try await ConvexService.withDeadline(.milliseconds(30)) { () async throws -> Int in
                try await Task.sleep(for: .seconds(1))
                finished.withLock { $0 = true }
                return 1
            }
        }
        #expect(ContinuousClock.now - started < .milliseconds(800))
        // the abandoned call still runs to the end without resuming anyone twice
        for _ in 0 ..< 300 where !finished.withLock({ $0 }) {
            try await Task.sleep(for: .milliseconds(10))
        }
        #expect(finished.withLock { $0 })
    }
}

struct InFlightCallsTests {
    @Test(.timeLimit(.minutes(1)))
    func callersOfAPendingRequestShareOneNativeCall() async throws {
        let calls = InFlightCalls()
        let started = OSAllocatedUnfairLock(initialState: 0)
        let answered = OSAllocatedUnfairLock(initialState: false)
        func stops() -> Task<Int, Error> {
            calls.call("actions:getAllStops") {
                started.withLock { $0 += 1 }
                while !answered.withLock({ $0 }) {
                    try await Task.sleep(for: .milliseconds(1))
                }
                return 7
            }
        }

        // the first caller gives up at the deadline; recovery's caller joins its call
        await #expect(throws: ConvexService.ReadTimedOut.self) {
            try await ConvexService.withDeadline(.milliseconds(20)) { try await stops().value }
        }
        let recovery = stops()
        _ = calls.call("actions:getAllRoutes") { 1 }
        #expect(calls.count >= 1)

        answered.withLock { $0 = true }
        #expect(try await recovery.value == 7)
        #expect(started.withLock { $0 } == 1)

        // once answered, the next read asks again
        #expect(try await stops().value == 7)
        #expect(started.withLock { $0 } == 2)
    }

    @Test func theKeyIgnoresArgumentOrderButNotValuesOrResultType() {
        let ab = ConvexService.callKey("actions:getRouteBundle", ["routeId": 1.0, "includeShapes": true], RouteBundle.self)
        let ba = ConvexService.callKey("actions:getRouteBundle", ["includeShapes": true, "routeId": 1.0], RouteBundle.self)
        let other = ConvexService.callKey("actions:getRouteBundle", ["includeShapes": true, "routeId": 2.0], RouteBundle.self)
        let otherType = ConvexService.callKey("actions:getRouteBundle", ["includeShapes": true, "routeId": 1.0], String.self)
        #expect(ab == ba)
        #expect(ab != other)
        #expect(ab != otherType)
    }
}

struct PostHogConfigTests {
    /// Surveys retry in a tight loop while PostHog is blocked, draining the battery.
    @Test func surveysStayOff() {
        #expect(!Telemetry.postHogConfig().surveys)
    }
}

struct TelemetryCategoryTests {
    @Test func transportOutagesDontShareASlotWithRealBugs() {
        #expect(Telemetry.category(of: ClientError.InternalError(msg: "channel closed")) == .transport)
        #expect(Telemetry.category(of: ClientError.ServerError(msg: "Connection lost while action was in flight")) == .transport)
        #expect(Telemetry.category(of: URLError(.timedOut)) == .transport)
        #expect(Telemetry.category(of: ConvexService.ReadTimedOut()) == .transport)
        // a subscription update ConvexMobile couldn't decode
        #expect(Telemetry.category(of: ClientError.InternalError(msg: "The data couldn’t be read because it is missing.")) == .internal)
        #expect(Telemetry.category(of: ClientError.ServerError(msg: "Server Error")) == .server)
        #expect(Telemetry.category(of: DecodingError.dataCorrupted(.init(codingPath: [], debugDescription: ""))) == .decode)
    }
}

/// A `Telemetry.ErrorReporter` behind a network gate the test flips, and what it sent.
private final class Reports {
    let reporter: Telemetry.ErrorReporter
    private let reachable = OSAllocatedUnfairLock(initialState: true)
    private let captured = OSAllocatedUnfairLock(initialState: [String]())

    init() {
        let reachable = reachable, captured = captured
        reporter = Telemetry.ErrorReporter(
            isEnabled: { true },
            canReachNetwork: { reachable.withLock { $0 } },
            capture: { _, context, category in captured.withLock { $0.append("\(context)/\(category)") } }
        )
    }

    var canReachNetwork: Bool {
        get { reachable.withLock { $0 } }
        set { reachable.withLock { $0 = newValue } }
    }

    var sent: [String] { captured.withLock { $0 } }
}

struct ErrorReporterTests {
    @Test func transportFailuresAreDroppedWhileTheNetworkIsOutOfReach() {
        let reports = Reports()
        reports.canReachNetwork = false
        reports.reporter.report(ConvexService.ReadTimedOut(), "sync.routes")
        reports.reporter.report(URLError(.notConnectedToInternet), "stops.fetchAll")
        #expect(reports.sent.isEmpty)
    }

    @Test func aDroppedFailureLeavesItsSlotForTheNextOne() {
        let reports = Reports()
        reports.canReachNetwork = false
        reports.reporter.report(ConvexService.ReadTimedOut(), "sync.routes")
        #expect(reports.sent.isEmpty)
        reports.canReachNetwork = true
        reports.reporter.report(ConvexService.ReadTimedOut(), "sync.routes")
        #expect(reports.sent == ["sync.routes/transport"])
    }

    @Test func otherFailuresAreSentWithoutANetwork() {
        let reports = Reports()
        reports.canReachNetwork = false
        reports.reporter.report(DecodingError.dataCorrupted(.init(codingPath: [], debugDescription: "")), "sync.routes")
        reports.reporter.report(ClientError.ServerError(msg: "Server Error"), "sync.routes")
        #expect(reports.sent == ["sync.routes/decode", "sync.routes/server"])
    }

    @Test func eachContextAndCategoryIsSentOncePerLaunch() {
        let reports = Reports()
        for _ in 0 ..< 3 {
            reports.reporter.report(ConvexService.ReadTimedOut(), "sync.routes")
        }
        reports.reporter.report(ConvexService.ReadTimedOut(), "stops.fetchAll")
        #expect(reports.sent == ["sync.routes/transport", "stops.fetchAll/transport"])
    }

    @Test func theNetworkIsOnlyOutOfReachInTheBackgroundOrWhenKnownMissing() {
        #expect(Telemetry.canReachNetwork(inForeground: true, networkSatisfied: true))
        #expect(Telemetry.canReachNetwork(inForeground: true, networkSatisfied: nil))
        #expect(!Telemetry.canReachNetwork(inForeground: true, networkSatisfied: false))
        #expect(!Telemetry.canReachNetwork(inForeground: false, networkSatisfied: true))
        #expect(!Telemetry.canReachNetwork(inForeground: false, networkSatisfied: nil))
    }
}

struct ResubscribeTests {
    @Test func backsOffFromTwoSecondsToThirty() {
        var resubscribe = Resubscribe()
        var delays: [Duration] = []
        for _ in 0 ..< 6 {
            _ = resubscribe.failed()
            delays.append(resubscribe.delay)
            resubscribe.waited()
        }
        #expect(delays == [2, 4, 8, 16, 30, 30].map { .seconds($0) })
    }

    @Test func reportsOnceAFailureKeepsRepeating() {
        var resubscribe = Resubscribe()
        let reports = (0 ..< 5).map { _ in resubscribe.failed() }
        // from the 3rd on, so a later decode failure still reaches its own telemetry slot
        #expect(reports == [false, false, true, true, true])
    }

    @Test func anUpdateStartsOver() {
        var resubscribe = Resubscribe()
        for _ in 0 ..< 2 {
            _ = resubscribe.failed()
            resubscribe.waited()
        }
        resubscribe.received()
        #expect(resubscribe.delay == .seconds(2))
        let reports = (0 ..< 3).map { _ in resubscribe.failed() }
        #expect(reports == [false, false, true])
    }
}
