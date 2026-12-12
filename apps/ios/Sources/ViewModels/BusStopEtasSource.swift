import SwiftUI

/// The minutes until a bus reaches one of the stops still ahead of it, from
/// `queries:busStopEtas`: the number `queries:stopArrivals` gives that stop.
struct BusStopEta: Decodable, Equatable {
    let stopId: Int
    let etaMinutes: Int
}

/// Where a bus's minutes to every stop ahead come from: Convex in the app, a
/// script in tests.
struct BusStopEtasSource {
    /// Again on every change.
    var etas: (_ vehicleId: String) -> AsyncThrowingStream<[BusStopEta], Error>

    static let convex = BusStopEtasSource { vehicleId in
        ConvexService.shared.updates("queries:busStopEtas", with: ["vehicleId": vehicleId])
    }
}

extension EnvironmentValues {
    @Entry var busStopEtasSource = BusStopEtasSource.convex
}
