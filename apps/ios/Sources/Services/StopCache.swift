import Foundation

/// The last good stop list, in one atomic file beside `ShapeCache`'s: it is
/// always read and replaced whole, and needs no store migration.
actor StopCache {
    private let file: URL?
    private var memory: Data?

    /// Kept in memory only without a `file`.
    init(file: URL?) {
        self.file = file
    }

    /// Empty when nothing is saved or the file can't be read.
    func read() -> [PlainStop] {
        let data = if let file {
            try? Data(contentsOf: file)
        } else {
            memory
        }
        guard let data else { return [] }
        return (try? JSONDecoder().decode([PlainStop].self, from: data)) ?? []
    }

    func write(_ stops: [PlainStop]) {
        do {
            let data = try JSONEncoder().encode(stops)
            if let file {
                try data.write(to: file, options: .atomic)
            } else {
                memory = data
            }
        } catch {
            Telemetry.report(error, "cache.stops")
        }
    }
}
