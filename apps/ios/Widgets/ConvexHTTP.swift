import Foundation

/// Convex over plain HTTP for the widget extension, which can't hold a
/// subscription: one request per call, to the deployment the app's build uses.
enum ConvexHTTP {
    static let url = URL(string: Bundle.main.requiredString("BusuConvexURL"))!

    /// URLSession's own 60 s outlasts the 30 s iOS gives a widget to reload. At
    /// 8 s the station list, the wake and the arrivals fit one after another.
    private static let timeout: TimeInterval = 8

    enum Kind: String {
        case query, mutation, action
    }

    struct Failure: Error {
        let message: String
    }

    private struct Response<Value: Decodable>: Decodable {
        let status: String
        let value: Value?
        let errorMessage: String?
    }

    static func call<Value: Decodable>(
        _ kind: Kind,
        _ path: String,
        args: [String: Double] = [:],
        as _: Value.Type = Value.self
    ) async throws -> Value? {
        var request = URLRequest(url: url.appending(path: "api/\(kind.rawValue)"))
        request.httpMethod = "POST"
        request.timeoutInterval = timeout
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONSerialization.data(withJSONObject: ["path": path, "args": args, "format": "json"])
        let (data, _) = try await URLSession.shared.data(for: request)
        let response = try JSONDecoder().decode(Response<Value>.self, from: data)
        guard response.status == "success" else { throw Failure(message: response.errorMessage ?? response.status) }
        return response.value
    }
}
