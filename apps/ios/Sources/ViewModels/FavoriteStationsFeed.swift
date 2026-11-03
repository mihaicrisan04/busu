import Foundation

/// The live arrivals for every starred station on the Schedules board, held
/// by the board rather than its rows: a lazy row scrolling in and out would
/// otherwise open and close its station's subscription every time.
@MainActor
final class FavoriteStationsFeed: ObservableObject {
    private var models: [Int: StopArrivalsModel] = [:]

    /// The station's model, made on first ask; it fills once `follow` runs.
    func model(for stopId: Int) -> StopArrivalsModel {
        if let model = models[stopId] {
            return model
        }
        let model = StopArrivalsModel()
        models[stopId] = model
        return model
    }

    /// Keeps every station subscribed until cancelled; drive it from
    /// `.task(id:)` on the stations' ids, so unstarring one drops its feed.
    func follow(_ stopIds: [Int]) async {
        models = models.filter { stopIds.contains($0.key) }
        await withTaskGroup(of: Void.self) { group in
            for stopId in stopIds {
                let model = model(for: stopId)
                group.addTask { await model.subscribe(stopId: stopId) }
            }
        }
    }
}
