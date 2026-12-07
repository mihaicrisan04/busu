import SwiftUI

/// The live arrivals for a list's stations (Schedules' starred ones, Search's
/// nearby, starred and first matches), held by the list rather than its rows:
/// a lazy row scrolling in and out would otherwise drop its buses and open and
/// close its station's subscription every time. A change to the list starts
/// and stops only the stations that came and went.
@MainActor
final class LiveStationsFeed: ObservableObject {
    private var models: [Int: StopArrivalsModel] = [:]
    private var subscriptions: [Int: Task<Void, Never>] = [:]

    /// The station's model, made on first ask; it fills once followed.
    func model(for stopId: Int) -> StopArrivalsModel {
        if let model = models[stopId] {
            return model
        }
        let model = StopArrivalsModel()
        models[stopId] = model
        return model
    }

    /// Subscribes the stations new to the list `delay` from now, so ones
    /// typed past never do, and drops the ones no longer in it.
    func follow(_ stopIds: [Int], after delay: Duration, from source: StationArrivalsSource) {
        let wanted = Set(stopIds)
        for (stopId, subscription) in subscriptions where !wanted.contains(stopId) {
            subscription.cancel()
        }
        subscriptions = subscriptions.filter { wanted.contains($0.key) }
        models = models.filter { wanted.contains($0.key) }
        for stopId in wanted where subscriptions[stopId] == nil {
            let model = model(for: stopId)
            subscriptions[stopId] = Task {
                try? await Task.sleep(for: delay)
                guard !Task.isCancelled else { return }
                await model.subscribe(stopId: stopId, from: source)
            }
        }
    }

    /// Off screen: every subscription ends, the buses stay for coming back.
    func stop() {
        subscriptions.values.forEach { $0.cancel() }
        subscriptions = [:]
    }
}

extension View {
    /// Keeps `feed` following `stopIds` while this view is on screen.
    func following(_ stopIds: [Int], in feed: LiveStationsFeed, after delay: Duration = .zero) -> some View {
        modifier(Following(stopIds: stopIds, feed: feed, delay: delay))
    }
}

/// A hidden tab's list still changes (a station starred on the map): it
/// follows that once it's back on screen.
private struct Following: ViewModifier {
    let stopIds: [Int]
    let feed: LiveStationsFeed
    let delay: Duration

    @Environment(\.stationArrivalsSource) private var source
    @State private var isOnScreen = false

    func body(content: Content) -> some View {
        content
            .onAppear {
                isOnScreen = true
                feed.follow(stopIds, after: delay, from: source)
            }
            .onChange(of: stopIds) {
                if isOnScreen {
                    feed.follow(stopIds, after: delay, from: source)
                }
            }
            .onDisappear {
                isOnScreen = false
                feed.stop()
            }
    }
}
