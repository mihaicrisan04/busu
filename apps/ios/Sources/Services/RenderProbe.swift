import Foundation
import os

/// Counts how often a view's body (or the map's update pass) runs. Debug
/// builds only: `RenderBudgetTests` holds each screen to a redraw budget with
/// it, and Instruments shows every hit as a signpost under "render". The counts
/// are one per process: tests that read them run one at a time.
enum RenderProbe {
    #if DEBUG
        @MainActor private(set) static var counts: [String: Int] = [:]
        private static let signposter = OSSignposter(subsystem: Bundle.main.bundleIdentifier ?? "busu", category: "render")

        @MainActor static func reset() {
            counts = [:]
        }
    #endif

    @MainActor @inline(__always)
    static func hit(_ name: StaticString) {
        #if DEBUG
            counts["\(name)", default: 0] += 1
            signposter.emitEvent(name)
        #endif
    }
}
