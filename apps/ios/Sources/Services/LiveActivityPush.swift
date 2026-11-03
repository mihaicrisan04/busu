import ActivityKit
import ConvexMobile
import Foundation

/// Hands a Live Activity's push token to the backend, which keeps the activity
/// updated over APNs while the app is closed: registered on its first token,
/// told about every rotation, and ended with the activity. The backend id is
/// kept per activity, so a relaunch carries on with the same registration.
enum LiveActivityPush {
    struct Registration {
        let kind: String
        let stopId: Int
        let stationName: String
        var vehicleId: String?
        var routeShortName: String?
        let expiresAt: Date

        var args: [String: ConvexEncodable?] {
            var args: [String: ConvexEncodable?] = [
                "platform": "ios",
                "kind": kind,
                "stopId": Double(stopId),
                "stationName": stationName,
                "expiresAt": expiresAt.timeIntervalSince1970 * 1000
            ]
            // optional fields are left out: the validators reject null
            if let vehicleId {
                args["vehicleId"] = vehicleId
            }
            if let routeShortName {
                args["routeShortName"] = routeShortName
            }
            return args
        }
    }

    private static let defaults = UserDefaults.standard
    private static let idsKey = "liveActivityPush.ids"

    /// Runs for as long as the activity hands out tokens.
    static func keepRegistered(_ activity: Activity<some ActivityAttributes>, _ registration: Registration) async {
        for await token in activity.pushTokenUpdates {
            let pushToken = token.map { String(format: "%02x", $0) }.joined()
            do {
                if let id = ids[activity.id] {
                    try await ConvexService.shared.client.mutation(
                        "liveActivities:updateToken", with: ["id": id, "pushToken": pushToken]
                    )
                } else {
                    var args = registration.args
                    args["pushToken"] = pushToken
                    let id: String = try await ConvexService.shared.client.mutation("liveActivities:start", with: args)
                    ids[activity.id] = id
                }
            } catch {
                Telemetry.report(error, "liveActivity.register")
            }
        }
    }

    static func end(activityId: String) async {
        guard let id = ids[activityId] else { return }
        ids[activityId] = nil
        do {
            try await ConvexService.shared.client.mutation("liveActivities:end", with: ["id": id])
        } catch {
            Telemetry.report(error, "liveActivity.end")
        }
    }

    /// Ends the registrations of activities dismissed while the app was closed.
    static func endMissing(running: Set<String>) async {
        for activityId in ids.keys where !running.contains(activityId) {
            await end(activityId: activityId)
        }
    }

    private static var ids: [String: String] {
        get { defaults.dictionary(forKey: idsKey) as? [String: String] ?? [:] }
        set { defaults.set(newValue, forKey: idsKey) }
    }
}
