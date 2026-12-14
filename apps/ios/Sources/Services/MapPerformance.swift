struct MapPerformanceOptions: Codable, Equatable {
    var camera = true
    var draw = true
    var chevrons = true
    var stops = true
    var vehicles = true
    var sheet = true
    var live = true
    var slow = false
}

/// Keep the hot call sites inert in optimized shipping builds.
@MainActor
enum MapProbe {
    @inline(__always) static var options: MapPerformanceOptions {
        #if DEBUG
            MapPerformance.shared.options
        #else
            MapPerformanceOptions()
        #endif
    }

    @inline(__always) static func mark(_ name: StaticString) {
        #if DEBUG
            MapPerformance.shared.mark(name)
        #endif
    }

    @inline(__always) static func count(_ name: String, _ amount: Int = 1) {
        #if DEBUG
            MapPerformance.shared.count(name, amount)
        #endif
    }
}

#if DEBUG
    import Observation
    import os
    import UIKit

    /// Only completed interactions are observable. Sampling must never invalidate the map.
    @MainActor @Observable
    final class MapPerformance: NSObject {
        static let shared = MapPerformance()

        typealias Options = MapPerformanceOptions

        struct Event: Codable {
            let name: String
            let elapsedMS: Double
        }

        struct Session: Codable, Identifiable {
            let id: UUID
            let started: Date
            let action: String
            let options: Options
            var build = Bundle.main.object(forInfoDictionaryKey: "BusuGitSHA") as? String
            var durationMS = 0.0
            var events: [Event] = []
            var counts: [String: Int] = [:]
            var longestIntervalMS = 0.0
            var gaps = 0
            var callbackIntervals = 0
            var expectedIntervalMS: Double?
            var firstCallbackMS: Double?

            @discardableResult
            mutating func sample(delta: Double, interval: Double) -> Bool {
                guard delta > 0, interval > 0 else { return false }
                if expectedIntervalMS == nil {
                    expectedIntervalMS = interval * 1000
                }
                callbackIntervals += 1
                longestIntervalMS = max(longestIntervalMS, delta * 1000)
                guard delta > interval * 1.5 else { return false }
                gaps += 1
                return true
            }
        }

        var recording = false {
            didSet {
                if !recording {
                    finish("Stopped")
                }
            }
        }

        var isDefault: Bool {
            options == Options() && !recording && sessions.isEmpty
        }

        var options = Options()
        private(set) var sessions: [Session] = []
        @ObservationIgnored private var current: Session?
        @ObservationIgnored private var start = 0.0
        @ObservationIgnored private var lastFrame: Double?
        @ObservationIgnored private var baseline: [String: Int] = [:]
        @ObservationIgnored private var link: CADisplayLink?
        @ObservationIgnored private var timeout: Task<Void, Never>?
        @ObservationIgnored private var interval: OSSignpostIntervalState?
        private let log = OSSignposter(subsystem: Bundle.main.bundleIdentifier ?? "busu", category: "Map interaction")

        func pathChanged(to destination: MapDestination?) {
            guard recording else { return }
            switch destination {
            case let .line(line): begin((line.tappedVehicleId == nil ? "Line " : "Bus ") + line.shortName)
            case .station: begin("Station")
            case nil: begin("Close", closing: true)
            }
        }

        func begin(_ action: String, closing: Bool = false) {
            finish("Interrupted")
            guard recording else { return }
            start = CACurrentMediaTime()
            current = Session(id: UUID(), started: .now, action: action, options: options)
            baseline = RenderProbe.counts
            interval = log.beginInterval("Map interaction", id: log.makeSignpostID(), "\(action, privacy: .public)")
            lastFrame = nil
            let display = CADisplayLink(target: self, selector: #selector(frame))
            display.add(to: .main, forMode: .common)
            link = display
            let deadline = ContinuousClock.now + .seconds(closing ? 1 : 4)
            timeout = Task { [weak self] in
                try? await Task.sleep(until: deadline, clock: .continuous)
                if !Task.isCancelled {
                    self?.finish("Window ended")
                }
            }
        }

        @objc private func frame(_ display: CADisplayLink) {
            let now = CACurrentMediaTime()
            if let lastFrame {
                let delta = now - lastFrame
                let interval = display.targetTimestamp - display.timestamp
                if current?.sample(delta: delta, interval: interval) == true {
                    let gapMS = delta * 1000
                    log.emitEvent("Display gap", "\(gapMS) ms")
                    let name = "Callback gap \(Int(gapMS.rounded())) ms"
                    current?.events.append(Event(name: name, elapsedMS: (now - start) * 1000))
                }
            } else {
                current?.firstCallbackMS = (now - start) * 1000
                mark("First display callback")
            }
            lastFrame = now
        }

        func mark(_ name: StaticString) {
            guard current != nil else { return }
            log.emitEvent(name)
            current?.events.append(Event(name: name.description, elapsedMS: (CACurrentMediaTime() - start) * 1000))
        }

        func count(_ key: String, _ amount: Int = 1) {
            current?.counts[key, default: 0] += amount
        }

        func finish(_ reason: StaticString) {
            guard current != nil else { return }
            mark(reason)
            if let interval {
                log.endInterval("Map interaction", interval)
            }
            interval = nil
            link?.invalidate()
            link = nil
            timeout?.cancel()
            timeout = nil
            guard var session = current else { return }
            current = nil
            session.durationMS = (CACurrentMediaTime() - start) * 1000
            for (name, value) in RenderProbe.counts {
                let hits = value - baseline[name, default: 0]
                if hits > 0 {
                    session.counts[name] = hits
                }
            }
            sessions.insert(session, at: 0)
            if sessions.count > 20 {
                sessions.removeLast()
            }
        }

        func clear() {
            finish("Cleared")
            sessions = []
        }

        func reset() {
            recording = false
            options = Options()
            clear()
        }
    }
#endif
