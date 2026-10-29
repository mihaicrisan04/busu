import Combine
import Network

/// Whether the phone has a network at all. It changes the moment the phone loses
/// it, unlike the Convex socket, which only notices a dead connection after ~30s
/// of silence. Nil until the first reading.
final class NetworkPath {
    static let shared = NetworkPath()
    let isSatisfied = CurrentValueSubject<Bool?, Never>(nil)

    private let monitor = NWPathMonitor()

    private init() {
        monitor.pathUpdateHandler = { [isSatisfied] path in
            isSatisfied.send(path.status == .satisfied)
        }
        monitor.start(queue: DispatchQueue(label: "busu.network-path"))
    }
}
