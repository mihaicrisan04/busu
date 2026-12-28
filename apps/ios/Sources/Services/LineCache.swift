import Foundation

/// The lines opened before, one atomic file each. A file that's missing, cut
/// short or from a build that saved something else reads as a line never opened.
actor LineCache {
    private let directory: URL?
    private var memory: [Int: Data] = [:]

    /// Without a directory lines last as long as the cache does.
    init(directory: URL?) {
        self.directory = directory
    }

    func read(routeId: Int) -> FullLine? {
        let data = if let directory {
            try? Data(contentsOf: directory.appending(path: "\(routeId).json"))
        } else {
            memory[routeId]
        }
        guard let data, let line = try? JSONDecoder().decode(FullLine.self, from: data),
              line.hasEveryPart, line.bundle.route.routeId == routeId else { return nil }
        return line
    }

    func write(_ line: FullLine) {
        let routeId = line.bundle.route.routeId
        do {
            let data = try JSONEncoder().encode(line)
            guard let directory else {
                memory[routeId] = data
                return
            }
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            try data.write(to: directory.appending(path: "\(routeId).json"), options: .atomic)
        } catch {
            Telemetry.report(error, "cache.line")
        }
    }
}
