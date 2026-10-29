import Foundation

/// One native call per distinct request while it's pending. A caller that gave
/// up at the deadline leaves its call running, so the next caller joins it
/// instead of piling another one onto a backend that isn't answering.
final class InFlightCalls: @unchecked Sendable {
    private let lock = NSLock()
    private var calls: [String: (id: UUID, task: Any)] = [:]

    func call<T>(_ key: String, _ operation: @escaping () async throws -> T) -> Task<T, Error> {
        lock.lock()
        defer { lock.unlock() }
        if let pending = calls[key]?.task as? Task<T, Error> {
            return pending
        }
        let id = UUID()
        let task = Task<T, Error> {
            defer { finish(key, id) }
            return try await operation()
        }
        calls[key] = (id, task)
        return task
    }

    var count: Int {
        lock.lock()
        defer { lock.unlock() }
        return calls.count
    }

    private func finish(_ key: String, _ id: UUID) {
        lock.lock()
        defer { lock.unlock() }
        if calls[key]?.id == id {
            calls[key] = nil
        }
    }
}
