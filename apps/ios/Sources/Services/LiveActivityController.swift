import ActivityKit
import ConvexMobile
import Foundation
import Observation

/// The app's Live Activities: one bus followed to a station, and one station
/// watched. Each registers its push token with the backend (`LiveActivityPush`),
/// which keeps it updated while the app is closed; while the app runs it
/// updates them itself too, so they stay live on a backend that can't push.
/// Starting another of the same kind ends the current one. After the Busu+
/// gift they're Busu+ only: no start without it, and a running one ends
/// locked when access does (BUSU-122).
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

    private(set) var areEnabled = ActivityAuthorizationInfo().areActivitiesEnabled

    /// The station on the lock screen, for its sheet's watch button: set from
    /// the tap, before the activity is up.
    var watchedStopId: Int? {
        watched?.stopId
    }

    /// An activity from the moment it's asked for until it ends.
    private struct Tracked {
        let stopId: Int
        let task: Task<Void, Never>
    }

    private var watched: Tracked?
    @ObservationIgnored private var followed: Tracked?

    private init() {
        Task { [weak self] in
            for await enabled in ActivityAuthorizationInfo().activityEnablementUpdates {
                self?.areEnabled = enabled
            }
        }
    }

    /// Starting one needs Busu+: the gift is over and nothing was bought.
    var isLocked: Bool {
        PlusStore.shared.isLocked
    }

    func follow(arrival: StopArrival, stopId: Int, stopName: String) {
        guard areEnabled, unlocked(.lockScreen) else { return }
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
        let state = FollowAttributes.ContentState(arrival, at: now)
        followed?.task.cancel()
        followed = Tracked(stopId: stopId, task: Task { [weak self] in
            await Self.endAll(FollowAttributes.self)
            guard !Task.isCancelled else { return }
            do {
                try await Self.trackFollow(Self.request(attributes, Self.content(state)))
            } catch {
                Telemetry.report(error, "follow.start")
            }
            self?.finished(\.followed)
        })
    }

    func watch(stopId: Int, stopName: String) {
        guard areEnabled, unlocked(.stationWatch) else { return }
        let attributes = StationWatchAttributes(
            stopId: stopId, stopName: stopName, tone: BrandTheme.shared.tone, startedAt: Date()
        )
        let state = StationWatchAttributes.ContentState(rows: [], updatedAt: UnixTime(Date()))
        watched?.task.cancel()
        watched = Tracked(stopId: stopId, task: Task { [weak self] in
            await Self.endAll(StationWatchAttributes.self)
            guard !Task.isCancelled else { return }
            do {
                try await Self.trackWatch(Self.request(attributes, Self.content(state)))
            } catch {
                Telemetry.report(error, "watch.start")
            }
            self?.finished(\.watched)
        })
    }

    /// Locked, the paywall opens on `slide` instead.
    private func unlocked(_ slide: PlusHeroSlide) -> Bool {
        guard isLocked else { return true }
        PlusPaywallPresenter.present(.liveActivity, slide: slide)
        return false
    }

    func stopWatching() {
        watched?.task.cancel()
        watched = nil
        Task { await Self.endAll(StationWatchAttributes.self) }
    }

    /// Picks running activities back up after the app was relaunched, or ends
    /// them if their time ran out meanwhile, and ends the push registrations of
    /// those that ended while it was closed. A stale one (no update for a
    /// while) is picked up too, or it would sit there for hours.
    func resume() {
        let follow = Self.running(FollowAttributes.self)
        let watch = Self.running(StationWatchAttributes.self)
        if followed == nil, let follow {
            followed = Tracked(stopId: follow.attributes.stopId, task: Task { [weak self] in
                await Self.trackFollow(follow)
                self?.finished(\.followed)
            })
        }
        if watched == nil, let watch {
            watched = Tracked(stopId: watch.attributes.stopId, task: Task { [weak self] in
                await Self.trackWatch(watch)
                self?.finished(\.watched)
            })
        }
        let running = Set([follow?.id, watch?.id].compactMap(\.self))
        Task { await LiveActivityPush.shared.endMissing(running: running) }
    }

    /// An activity that ended on its own frees its slot; a cancelled one was
    /// replaced or stopped, and its slot already moved on.
    private func finished(_ slot: ReferenceWritableKeyPath<LiveActivityController, Tracked?>) {
        guard !Task.isCancelled else { return }
        self[keyPath: slot] = nil
    }

    private static func trackFollow(_ activity: Activity<FollowAttributes>) async {
        let target = activity.attributes
        await track(activity, registration: .init(
            kind: .bus,
            stopId: target.stopId,
            stationName: target.stopName,
            vehicleId: target.vehicleId,
            routeShortName: target.line,
            expiresAt: target.startedAt.addingTimeInterval(followDuration),
            appUserId: PlusStore.shared.appUserID
        ), update: updateFollow)
    }

    private static func trackWatch(_ activity: Activity<StationWatchAttributes>) async {
        let target = activity.attributes
        await track(activity, registration: .init(
            kind: .station,
            stopId: target.stopId,
            stationName: target.stopName,
            expiresAt: target.startedAt.addingTimeInterval(watchDuration),
            appUserId: PlusStore.shared.appUserID
        ), update: updateWatch)
    }

    private enum Ending {
        case over, locked
    }

    /// Keeps the activity registered for pushes and updated by the app until
    /// its registration expires, `update` returns, it's ended or dismissed
    /// elsewhere, or Busu+ ends, which ends it on its locked content.
    private static func track<A: ActivityAttributes>(
        _ activity: Activity<A>,
        registration: LiveActivityPush.Registration,
        update: @escaping (Activity<A>) async -> Void
    ) async where A.ContentState: LockableContent {
        let push = Task { await LiveActivityPush.shared.keepRegistered(activity, registration) }
        let ending = await withTaskGroup(of: Ending.self) { group in
            group.addTask {
                try? await Task.sleep(for: .seconds(max(0, registration.expiresAt.timeIntervalSinceNow)))
                return .over
            }
            group.addTask {
                await update(activity)
                return .over
            }
            group.addTask {
                for await state in activity.activityStateUpdates where state == .ended || state == .dismissed {
                    return .over
                }
                return .over
            }
            group.addTask {
                await untilLocked()
                return .locked
            }
            let first = await group.next() ?? .over
            group.cancelAll()
            return first
        }
        push.cancel()
        // not tied to this task: a replaced activity's registration ends too
        Task { await LiveActivityPush.shared.end(activityId: activity.id) }
        // replaced by a newer one, which ends this itself
        guard !Task.isCancelled else { return }
        switch ending {
        case .over:
            await activity.end(nil, dismissalPolicy: .after(Date().addingTimeInterval(dismissal)))
        case .locked:
            var state = activity.content.state
            state.locked = true
            await activity.end(ActivityContent(state: state, staleDate: nil), dismissalPolicy: .default)
        }
    }

    /// Returns once Busu+ is off for sure: looked at when access is due to
    /// change, and every minute for a refund or a Developer override.
    private static func untilLocked() async {
        let store = PlusStore.shared
        while !Task.isCancelled {
            if await store.isLockConfirmed() {
                return
            }
            let wait = min(store.nextAccessChange?.timeIntervalSinceNow ?? 60, 60)
            try? await Task.sleep(for: .seconds(max(1, wait)))
        }
    }

    /// Returns once the bus has reached or passed the station: gone from the list
    /// after being at the stop or due, or missing for longer than a sync hiccup.
    private static func updateFollow(_ activity: Activity<FollowAttributes>) async {
        let target = activity.attributes
        var current = activity.content.state
        var wasAtStation = current.atStation
        var missingSince: Date?
        await subscribeArrivals(stopId: target.stopId, as: StopArrival.self, failure: "follow.arrivals") { arrivals in
            let now = Date()
            guard let bus = arrivals.first(where: { $0.vehicleId == target.vehicleId }) else {
                let missing = missingSince ?? now
                missingSince = missing
                return !(wasAtStation || current.dueDate <= now || now.timeIntervalSince(missing) >= missingGrace)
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
            return true
        }
    }

    /// The station's live buses over its day's timetable, by the station
    /// widget's rules, sent on whenever what the activity shows would change.
    /// The backend re-sends the buses on every sync tick, so a bus that's due
    /// or gone is redrawn within one. The timetable doesn't hold the buses up.
    private static func updateWatch(_ activity: Activity<StationWatchAttributes>) async {
        let board = WatchedBoard(activity)
        let stopId = activity.attributes.stopId
        await withTaskGroup(of: Void.self) { group in
            group.addTask { @MainActor in
                board.passes = await dayPasses(stopId: stopId)
                await board.redraw()
            }
            group.addTask { @MainActor in
                await subscribeArrivals(stopId: stopId, as: StationFeed.LiveRow.self, failure: "watch.arrivals") { rows in
                    let now = Date()
                    board.live = rows.map { $0.arrival(fetchedAt: now) }
                    await board.redraw()
                    return true
                }
            }
        }
    }

    /// A watched station's latest buses and passes, and what its activity shows.
    @MainActor
    private final class WatchedBoard {
        let activity: Activity<StationWatchAttributes>
        var live: [StationCountdown.Arrival] = []
        var passes: [StationCountdown.Pass] = []
        private var current: StationWatchAttributes.ContentState

        init(_ activity: Activity<StationWatchAttributes>) {
            self.activity = activity
            current = activity.content.state
        }

        func redraw() async {
            let now = Date()
            let state = StationWatchAttributes.ContentState(
                StationCountdown.watchRows(live: live, scheduled: passes, at: now), at: now
            )
            guard state.shown(at: now) != current.shown(at: now) || isDue(current.updatedAt, at: now) else { return }
            current = state
            await activity.update(content(state))
        }
    }

    /// `queries:stopArrivals` for as long as `handle` says to go on, resubscribing
    /// after a dropped connection.
    private static func subscribeArrivals<Row: Decodable>(
        stopId: Int, as _: Row.Type, failure: String, handle: ([Row]) async -> Bool
    ) async {
        var resubscribe = Resubscribe()
        while !Task.isCancelled {
            do {
                for try await rows in ConvexService.shared.client
                    .subscribe(to: "queries:stopArrivals", with: ["stopId": Double(stopId)], yielding: [Row].self)
                    .values {
                    resubscribe.received()
                    guard await handle(rows) else { return }
                }
            } catch {
                if resubscribe.failed() {
                    Telemetry.report(error, failure)
                }
            }
            if Task.isCancelled {
                break
            }
            try? await Task.sleep(for: resubscribe.delay)
            resubscribe.waited()
        }
    }

    /// The station's whole day of passes, read once: a watch lasts half an hour.
    /// A failed read retries with the feed's backoff; meanwhile the activity
    /// shows live buses alone.
    private static func dayPasses(stopId: Int) async -> [StationCountdown.Pass] {
        var retry = Resubscribe()
        while !Task.isCancelled {
            do {
                return try await ConvexService.shared.dayTimetable(stopId: stopId).flatMap(\.stationPasses)
            } catch {
                if retry.failed() {
                    Telemetry.report(error, "watch.timetable")
                }
            }
            if Task.isCancelled {
                break
            }
            try? await Task.sleep(for: retry.delay)
            retry.waited()
        }
        return []
    }

    /// Sent again even when nothing changed, so it doesn't go stale while the app runs.
    private static func isDue(_ updatedAt: UnixTime, at date: Date) -> Bool {
        date.timeIntervalSince(updatedAt.date) >= Freshness.activityRefresh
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
        ActivityContent(state: state, staleDate: staleDate(state.staleDate))
    }

    private static func content(
        _ state: StationWatchAttributes.ContentState
    ) -> ActivityContent<StationWatchAttributes.ContentState> {
        ActivityContent(state: state, staleDate: staleDate(state.staleDate))
    }

    /// Without a purchase, stale by the gift's end at the latest: the lock
    /// screen then shows it locked (`showsLocked`), Busu running or not.
    private static func staleDate(_ date: Date?) -> Date? {
        let store = PlusStore.shared
        guard !store.access.hasPurchase, let lock = store.nextAccessChange else { return date }
        return min(date ?? lock, lock)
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
            arrivesAt: UnixTime(date.addingTimeInterval(Double(arrival.etaMinutes) * 60)),
            atStation: arrival.stopsAway == 0,
            updatedAt: UnixTime(date)
        )
    }
}

extension StationWatchAttributes.ContentState {
    /// The station widget's rows as the activity's content, each with how far
    /// its time can be trusted: a fresh bus counts down, an aging one is its
    /// estimated time, a pass its scheduled one.
    init(_ rows: [StationCountdown.Row], at date: Date) {
        self.init(rows: rows.map { row in
            let (arrival, source, exact): (Date, Row.Source, Bool) = switch row.when {
            case let .countdown(arrival): (arrival, .live, false)
            case let .minutes(minutes): (date + Double(minutes) * 60, .live, false)
            case let .estimated(arrival): (arrival, .estimated, false)
            case let .scheduled(arrival, exact): (arrival, .scheduled, exact)
            }
            return Row(
                line: row.line, routeType: row.routeType, arrivesAt: UnixTime(arrival), source: source, exact: exact
            )
        }, updatedAt: UnixTime(date))
    }

    struct Shown: Equatable {
        let line: String
        let source: Row.Source
        let exact: Bool
        let minutes: Int
    }

    /// What the lock screen would show at `date`.
    func shown(at date: Date) -> [Shown] {
        rows.map {
            Shown(
                line: $0.line,
                source: $0.source,
                exact: $0.exact,
                minutes: StationCountdown.minutes(until: $0.arrivesAt.date, from: date)
            )
        }
    }
}
