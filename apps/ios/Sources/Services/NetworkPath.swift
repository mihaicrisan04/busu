import Combine
import Network

/// Whether the phone has a network at all. It changes the moment the phone loses
/// it, unlike the Convex socket, which only notices a dead connection after ~30s
/// of silence. Nil until the first reading.
final class NetworkPath {
    static let shared = NetworkPath()
    let isSatisfied = CurrentValueSubject<Bool?, Never>(nil)
    /// What carries the traffic, for transport reports. Nil until the first reading.
    let reading = CurrentValueSubject<NetworkReading?, Never>(nil)

    /// Each time the phone is back on a network, or moves to another one.
    var arrivals: AnyPublisher<Void, Never> {
        Self.arrivals(reading)
    }

    static func arrivals(_ readings: some Publisher<NetworkReading?, Never>) -> AnyPublisher<Void, Never> {
        readings.compactMap { $0?.interface }
            .removeDuplicates()
            .dropFirst()
            .filter { $0 != .offline }
            .map { _ in }
            .eraseToAnyPublisher()
    }

    private let monitor = NWPathMonitor()

    private init() {
        monitor.pathUpdateHandler = { [isSatisfied, reading] path in
            isSatisfied.send(path.status == .satisfied)
            reading.send(NetworkReading(path))
        }
        monitor.start(queue: DispatchQueue(label: "busu.network-path"))
    }
}

struct NetworkReading: Equatable {
    enum Interface: String {
        case wifi, cellular, wired, other
        case offline = "none"

        /// Wi-Fi before cellular: a VPN or a hotspot path also lists what it runs over.
        static func of(satisfied: Bool, uses: (NWInterface.InterfaceType) -> Bool) -> Self {
            guard satisfied else { return .offline }
            if uses(.wifi) {
                return .wifi
            }
            if uses(.cellular) {
                return .cellular
            }
            if uses(.wiredEthernet) {
                return .wired
            }
            return .other
        }
    }

    let interface: Interface
    let isExpensive: Bool
    let isConstrained: Bool
}

extension NetworkReading {
    init(_ path: NWPath) {
        self.init(
            interface: .of(satisfied: path.status == .satisfied, uses: path.usesInterfaceType),
            isExpensive: path.isExpensive,
            isConstrained: path.isConstrained
        )
    }
}
