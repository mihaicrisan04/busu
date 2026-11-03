import ActivityKit
import Combine
import Foundation
import Observation

/// The app's Live Activities: one bus followed to a station, and one station
/// watched. Each registers its push token with the backend (`LiveActivityPush`),
/// which keeps it updated while the app is closed; while the app runs it
/// updates them itself too, so they stay live on a backend that can't push.
/// Starting another of the same kind ends the current one.
@MainActor
@Observable
final class LiveActivityController {
    static let shared = LiveActivityController()

    /// However the bus does, following it ends this long after it started.
    static let followDuration: TimeInterval = 60 * 60
    static let watchDuration: TimeInterval = 30 * 60
    /// How long an ended activity stays on the lock screen.
    static let dismissal: TimeInterval = 60
    /// A bus missing from the list this long has passed, even if it wasn't due.
    static let missingGrace: TimeInterval = 60
    /// Sent again this often even when nothing changed, so a bus that's simply
    /// not moving doesn't go stale while the app runs.
    static let refreshEvery: TimeInterval = 2 * 60

    /// The station on the lock screen, for its sheet's watch button.
    private(set) var watchedStopId: Int?

    private struct Tracked {
        let id: String
        let task: Task<Void, Never>
    }

    @ObservationIgnored private var followed: Tracked?
    @ObservationIgnored private var watched: Tracked?
    /// The activity being started, so a quick second tap can't leave two.
    @ObservationIgnored private var startingFollow: Task<Void, Never>?
    @ObservationIgnored private var startingWatch: Task<Void, Never>?

    var areEnabled: Bool {
        ActivityAuthorizationInfo().areActivitiesEnabled
    }

    func follow(arrival: StopArrival, stopId: Int, stopName: String) {
        guard areEnabled else { return }
        let now = Date()
        let attributes = FollowAttributes(
            line: arrival.routeShortName,
            routeType: arrival.routeType,
            tone: BrandTheme.shared.tone,
            headsign: arrival.headsign,
            stopId: stopId,
            stopName: stopName,
            vehicleId: arrival.vehicleId,
            startedAt: now
        )
        followed?.task.cancel()
        followed = nil
        startingFollow?.cancel()
        startingFollow = Task {
            await Self.endAll(FollowAttributes.self)
            guard !Task.isCancelled else { return }
            do {
                let state = FollowAttributes.ContentState(arrival, at: now)
                try trackFollow(Self.request(attributes, Self.content(state)))
            } catch {
                Telemetry.report(error, "follow.start")
            }
        }
    }

    func watch(stopId: Int, stopName: String) {
        guard areEnabled else { return }
        let attributes = StationWatchAttributes(
            stopId: stopId, stopName: stopName, tone: BrandTheme.shared.tone, startedAt: Date()
        )
        watched?.task.cancel()
        watched = nil
        watchedStopId = stopId
        startingWatch?.cancel()
        startingWatch = Task {
            await Self.endAll(StationWatchAttributes.self)
            guard !Task.isCancelled else { return }
            do {
                let state = StationWatchAttributes.ContentState(rows: [], updatedAt: Date().timeIntervalSince1970)
                try trackWatch(Self.request(attributes, Self.content(state)))
            } catch {
                watchedStopId = nil
                Telemetry.report(error, "watch.start")
            }
        }
    }

    func stopWatching() {
        startingWatch?.cancel()
        watchedStopId = nil
        Task { await Self.endAll(StationWatchAttributes.self) }
    }

    /// Picks running activities back up after the app was relaunched, or ends
    /// them if their time ran out meanwhile, and drops the push registrations
    /// of those dismissed while it was closed. A stale one (no update for a
    /// while) is picked up too, or it would sit there for hours.
    func resume() {
        if let activity = Self.running(FollowAttributes.self), followed?.id != activity.id {
            trackFollow(activity)
        }
        if let activity = Self.running(StationWatchAttributes.self), watched?.id != activity.id {
            trackWatch(activity)
        }
        let running = [Self.running(FollowAttributes.self)?.id, Self.running(StationWatchAttributes.self)?.id]
        Task { await LiveActivityPush.shared.endMissing(running: Set(running.compactMap(\.self))) }
    }

    private func trackFollow(_ activity: Activity<FollowAttributes>) {
        let target = activity.attributes
        followed = track(
            activity,
            until: target.startedAt.addingTimeInterval(Self.followDuration),
            registration: .init(
                kind: .bus,
                stopId: target.stopId,
                stationName: target.stopName,
                vehicleId: target.vehicleId,
                routeShortName: target.line,
                expiresAt: target.startedAt.addingTimeInterval(Self.followDuration)
            ),
            update: Self.updateFollow
        ) {}
    }

    private func trackWatch(_ activity: Activity<StationWatchAttributes>) {
        let target = activity.attributes
        watchedStopId = target.stopId
        watched = track(
            activity,
            until: target.startedAt.addingTimeInterval(Self.watchDuration),
            registration: .init(
                kind: .station,
                stopId: target.stopId,
                stationName: target.stopName,
                expiresAt: target.startedAt.addingTimeInterval(Self.watchDuration)
            ),
            update: Self.updateWatch
        ) { [weak self] in
            if self?.watched?.id == activity.id {
                self?.watched = nil
                self?.watchedStopId = nil
            }
        }
    }

    /// Keeps the activity registered for pushes and updated by the app until
    /// its time is up, `update` returns, or it's ended or dismissed elsewhere.
    private func track<A: ActivityAttributes>(
        _ activity: Activity<A>,
        until deadline: Date,
        registration: LiveActivityPush.Registration,
        update: @escaping (Activity<A>) async -> Void,
        onEnd: @escaping () -> Void
    ) -> Tracked {
        Tracked(id: activity.id, task: Task {
            let push = Task { await LiveActivityPush.shared.keepRegistered(activity, registration) }
            await withTaskGroup(of: Void.self) { group in
                group.addTask {
                    try? await Task.sleep(for: .seconds(max(0, deadline.timeIntervalSinceNow)))
                }
                group.addTask { await update(activity) }
                group.addTask {
                    for await state in activity.activityStateUpdates where state == .ended || state == .dismissed {
                        return
                    }
                }
                await group.next()
                group.cancelAll()
            }
            push.cancel()
            onEnd()
            // not tied to this task: a replaced activity's registration ends too
            Task { await LiveActivityPush.shared.end(activityId: activity.id) }
            // replaced by a newer one, which ends this itself
            guard !Task.isCancelled else { return }
            await activity.end(nil, dismissalPolicy: .after(Date().addingTimeInterval(Self.dismissal)))
        })
    }

    /// Returns once the bus has reached or passed the station: gone from the list
    /// after being at the stop or due, or missing for longer than a sync hiccup.
    private static func updateFollow(_ activity: Activity<FollowAttributes>) async {
        let target = activity.attributes
        var current = activity.content.state
        var wasAtStation = current.atStation
        var missingSince: Date?
        var resubscribe = Resubscribe()
        while !Task.isCancelled {
            do {
                for try await arrivals in ConvexService.shared.client
                    .subscribe(
                        to: "queries:stopArrivals",
                        with: ["stopId": Double(target.stopId)],
                        yielding: [StopArrival].self
                    )
                    .values {
                    resubscribe.received()
                    let now = Date()
                    guard let bus = arrivals.first(where: { $0.vehicleId == target.vehicleId }) else {
                        let missing = missingSince ?? now
                        missingSince = missing
                        if wasAtStation || current.dueDate <= now || now.timeIntervalSince(missing) >= missingGrace {
                            return
                        }
                        continue
                    }
                    missingSince = nil
                    let state = FollowAttributes.ContentState(bus, at: now)
                    wasAtStation = wasAtStation || state.atStation
                    if state.atStation != current.atStation
                        || state.minutes(at: now) != current.minutes(at: now)
                        || isDue(current.updatedAt, at: now) {
                        current = state
                        await activity.update(content(state))
                    }
                }
            } catch {
                if resubscribe.failed() {
                    Telemetry.report(error, "follow.arrivals")
                }
            }
            if Task.isCancelled {
                break
            }
            try? await Task.sleep(for: resubscribe.delay)
            resubscribe.waited()
        }
    }

    /// The station sheet's own feed, live buses and timetable, sent on whenever
    /// what the activity shows would change.
    private static func updateWatch(_ activity: Activity<StationWatchAttributes>) async {
        let model = StopArrivalsModel()
        // not `objectWillChange.values`: its AsyncPublisher traps on a change
        // sent while the loop is busy updating the activity
        let changes = AsyncStream<Void>(bufferingPolicy: .bufferingNewest(1)) { continuation in
            let watch = model.objectWillChange.sink { continuation.yield() }
            continuation.onTermination = { _ in watch.cancel() }
        }
        let feed = Task { await model.subscribe(stopId: activity.attributes.stopId) }
        defer { feed.cancel() }
        var current = activity.content.state
        for await _ in changes {
            // objectWillChange fires before the change lands
            await Task.yield()
            guard model.hasLoaded else { continue }
            let now = Date()
            let state = StationWatchAttributes.ContentState(lines: model.lines, at: now)
            if state.shown(at: now) != current.shown(at: now) || isDue(current.updatedAt, at: now) {
                current = state
                await activity.update(content(state))
            }
        }
    }

    private static func isDue(_ updatedAt: Double, at date: Date) -> Bool {
        date.timeIntervalSince1970 - updatedAt >= refreshEvery
    }

    /// With a push token when the app may receive pushes; without one otherwise
    /// (no Push Notifications entitlement), still updated by the app.
    private static func request<A: ActivityAttributes>(
        _ attributes: A, _ content: ActivityContent<A.ContentState>
    ) throws -> Activity<A> {
        do {
            return try Activity.request(attributes: attributes, content: content, pushType: .token)
        } catch {
            return try Activity.request(attributes: attributes, content: content)
        }
    }

    private static func content(_ state: FollowAttributes.ContentState) -> ActivityContent<FollowAttributes.ContentState> {
        ActivityContent(state: state, staleDate: state.staleDate)
    }

    private static func content(
        _ state: StationWatchAttributes.ContentState
    ) -> ActivityContent<StationWatchAttributes.ContentState> {
        ActivityContent(state: state, staleDate: state.staleDate)
    }

    private static func running<A: ActivityAttributes>(_: A.Type) -> Activity<A>? {
        Activity<A>.activities.first { $0.activityState == .active || $0.activityState == .stale }
    }

    private static func endAll<A: ActivityAttributes>(_: A.Type) async {
        for activity in Activity<A>.activities {
            await activity.end(nil, dismissalPolicy: .immediate)
        }
    }
}

private extension FollowAttributes.ContentState {
    init(_ arrival: StopArrival, at date: Date) {
        self.init(
            arrivesAt: date.addingTimeInterval(Double(arrival.etaMinutes) * 60).timeIntervalSince1970,
            atStation: arrival.stopsAway == 0,
            updatedAt: date.timeIntervalSince1970
        )
    }
}

extension StationWatchAttributes.ContentState {
    /// The station's next three lines, one row each: a live bus or the
    /// timetable's next pass, as the station sheet lists them.
    init(lines: [StationLine], at date: Date) {
        var seen = Set<String>()
        let rows = lines
            .filter { seen.insert($0.routeShortName).inserted }
            .prefix(3)
            .compactMap { line -> Row? in
                let arrival = line.arrival.map { date.addingTimeInterval(Double($0.etaMinutes) * 60) } ?? line.scheduled?.date
                guard let arrival else { return nil }
                return Row(
                    line: line.routeShortName,
                    routeType: line.routeType,
                    arrivesAt: arrival.timeIntervalSince1970,
                    live: line.arrival != nil
                )
            }
        self.init(rows: Array(rows), updatedAt: date.timeIntervalSince1970)
    }

    /// What the lock screen would show at `date`: lines and their minutes.
    func shown(at date: Date) -> [String] {
        rows.map { "\($0.line) \($0.live) \(StationCountdown.minutes(until: $0.arrival, from: date))" }
    }
}
