/// `operation`'s value, or nil once `deadline` has passed. The operation is
/// cancelled then, so it has to stop on cancellation, as URLSession and
/// `Task.sleep` do.
func withTimeLimit<T: Sendable>(
    until deadline: ContinuousClock.Instant, _ operation: @escaping @Sendable () async -> T?
) async -> T? {
    await withTaskGroup(of: T?.self) { group in
        group.addTask { await operation() }
        group.addTask {
            try? await ContinuousClock().sleep(until: deadline)
            return nil
        }
        defer { group.cancelAll() }
        return await group.next() ?? nil
    }
}
