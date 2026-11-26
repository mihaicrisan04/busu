import ActivityKit
import Foundation

/// Follows one bus to one station as a Live Activity. While the app runs it
/// keeps the station's arrivals subscribed and moves the arrival date when the
/// bus's ETA changes; in between, the system counts the minutes down on its own.
/// One activity at a time: following another bus ends the current one.
@MainActor
final class LiveActivityController {
    static let shared = LiveActivityController()

    /// However the bus does, an activity ends this long after it started.
    static let maxDuration: TimeInterval = 60 * 60
    /// How long the ended activity stays on the lock screen.
    static let dismissal: TimeInterval = 60
    /// A bus missing from the list this long has passed, even if it wasn't due.
    static let missingGrace: TimeInterval = 60

    private var tracked: (id: String, task: Task<Void, Never>)?
    /// The follow being started, so a quick second follow can't leave two.
    private var starting: Task<Void, Never>?

    func follow(arrival: StopArrival, stopId: Int, stopName: String) {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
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
        tracked?.task.cancel()
        tracked = nil
        starting?.cancel()
        starting = Task {
            for activity in Activity<FollowAttributes>.activities {
                await activity.end(nil, dismissalPolicy: .immediate)
            }
            guard !Task.isCancelled else { return }
            do {
                let activity = try Activity.request(
                    attributes: attributes,
                    content: Self.content(FollowAttributes.ContentState(arrival, at: now))
                )
                track(activity)
            } catch {
                Telemetry.report(error, "follow.start")
            }
        }
    }

    /// Picks a running activity back up after the app was relaunched, or ends it
    /// if its time ran out meanwhile. A stale one (its countdown reached "now"
    /// while the app was away) is picked up too, or it would sit there for hours.
    func resume() {
        guard let activity = Activity<FollowAttributes>.activities.first(where: {
            $0.activityState == .active || $0.activityState == .stale
        }),
            tracked?.id != activity.id
        else { return }
        track(activity)
    }

    private func track(_ activity: Activity<FollowAttributes>) {
        tracked?.task.cancel()
        tracked = (activity.id, Task {
            await withTaskGroup(of: Void.self) { group in
                group.addTask {
                    let deadline = activity.attributes.startedAt.addingTimeInterval(Self.maxDuration)
                    try? await Task.sleep(for: .seconds(max(0, deadline.timeIntervalSinceNow)))
                }
                group.addTask { await Self.watch(activity) }
                // stale only means the countdown reached "now": the bus may
                // still be on its way, so keep watching until it really ends
                group.addTask {
                    for await state in activity.activityStateUpdates where state == .ended || state == .dismissed {
                        return
                    }
                }
                await group.next()
                group.cancelAll()
            }
            guard !Task.isCancelled else { return }
            await activity.end(nil, dismissalPolicy: .after(Date().addingTimeInterval(Self.dismissal)))
        })
    }

    /// Returns once the bus has reached or passed the station: gone from the list
    /// after being at the stop or due, or missing for longer than a sync hiccup.
    private static func watch(_ activity: Activity<FollowAttributes>) async {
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
                    if state.atStation != current.atStation || state.minutes(at: now) != current.minutes(at: now) {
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

    /// Stale once the minutes reach zero, so the activity reads "now" by itself.
    private static func content(
        _ state: FollowAttributes.ContentState
    ) -> ActivityContent<FollowAttributes.ContentState> {
        ActivityContent(state: state, staleDate: state.atStation ? nil : state.dueDate)
    }
}

private extension FollowAttributes.ContentState {
    init(_ arrival: StopArrival, at date: Date) {
        self.init(
            arrival: date.addingTimeInterval(Double(arrival.etaMinutes) * 60),
            atStation: arrival.stopsAway == 0
        )
    }
}
