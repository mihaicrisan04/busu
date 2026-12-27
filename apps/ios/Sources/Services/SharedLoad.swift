import Foundation

enum LoadState {
    case idle, loading, loaded, failed
}

/// A load that runs until it succeeds once. Every caller (first appearance,
/// recovery) joins the pending task instead of starting another: a ConvexMobile
/// call can't be cancelled, and Rust replays it on reconnect anyway.
@MainActor
final class SharedLoad {
    private(set) var state = LoadState.idle
    private var task: Task<Void, Never>?

    /// Starts `load` unless it already succeeded or is running, then waits for it.
    /// `again` starts one that succeeded too, for data that goes out of date.
    func run(again: Bool = false, _ load: @escaping @MainActor () async -> Bool) async {
        if task == nil, again || state != .loaded {
            state = .loading
            task = Task {
                state = await load() ? .loaded : .failed
                task = nil
            }
        }
        await task?.value
    }

    /// Waits for the load in flight, if any, without starting one.
    func settle() async {
        await task?.value
    }
}
