#if DEBUG

    import Combine
    import ConvexMobile
    import Foundation

    /// Answers every read and subscription from `backend.json`, the calls
    /// `e2e/record-fixtures.ts` recorded: the same lines at any hour, with no network.
    final class FixtureBackend: Backend {
        let socketState = CurrentValueSubject<WebSocketState?, Never>(.connected)
        private let fixtures: Fixtures

        init(fixtures: Fixtures = .bundled) {
            self.fixtures = fixtures
        }

        func read<T: Decodable>(_ name: String, with args: [String: ConvexEncodable?]) async throws -> T {
            try fixtures.decode(name, args)
        }

        /// One update, then silence: an open subscription nothing changes under.
        func subscribe<T: Decodable>(
            to name: String,
            with args: [String: ConvexEncodable?],
            yielding _: T.Type
        ) -> AnyPublisher<T, ClientError> {
            Result { try fixtures.decode(name, args) as T }
                .publisher
                .mapError { ClientError.InternalError(msg: "\($0)") }
                .append(Empty(completeImmediately: false))
                .eraseToAnyPublisher()
        }

        func startHeartbeat() {}
        func stopHeartbeat() {}
    }

    /// Recorded answers keyed `function?arg=value&arg=value`. A call gets the
    /// entry for its function whose args it all carries, the most specific
    /// first: `actions:getRouteBundle?routeId=14` answers whatever
    /// `includeShapes` says, unless an entry also names the call's `tripId`.
    struct Fixtures {
        struct Missing: Error {
            let call: String
        }

        private struct Entry {
            let function: String
            let args: [String: String]
            let answer: Data
        }

        private let entries: [Entry]

        static let bundled: Fixtures = {
            guard let url = Bundle.main.url(forResource: "backend", withExtension: "json"),
                  let fixtures = try? Fixtures(json: Data(contentsOf: url))
            else { preconditionFailure("backend.json is missing from the Debug bundle or unreadable") }
            return fixtures
        }()

        init(json: Data) throws {
            guard let answers = try JSONSerialization.jsonObject(with: json) as? [String: Any] else {
                throw CocoaError(.fileReadCorruptFile)
            }
            entries = try answers.map { key, answer in
                let parts = key.split(separator: "?", maxSplits: 1)
                let args = parts.dropFirst().first?.split(separator: "&").map { $0.split(separator: "=", maxSplits: 1) } ?? []
                return try Entry(
                    function: String(parts[0]),
                    args: Dictionary(uniqueKeysWithValues: args.map { (String($0[0]), String($0[1])) }),
                    answer: JSONSerialization.data(withJSONObject: answer, options: .fragmentsAllowed)
                )
            }
        }

        func decode<T: Decodable>(_ function: String, _ args: [String: ConvexEncodable?]) throws -> T {
            let call = args.compactMapValues(Self.canonical)
            let match = entries
                .filter { $0.function == function && $0.args.allSatisfy { call[$0.key] == $0.value } }
                .max { $0.args.count < $1.args.count }
            guard let match else { throw Missing(call: function) }
            return try JSONDecoder().decode(T.self, from: match.answer)
        }

        /// The text a fixture key spells an argument as. Lists can't key one.
        private static func canonical(_ value: ConvexEncodable?) -> String? {
            switch value {
            case let text as String: text
            case let flag as Bool: String(flag)
            case let number as Double: number == number.rounded() ? String(Int(number)) : String(number)
            default: nil
            }
        }
    }

#endif
