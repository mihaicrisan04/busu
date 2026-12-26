import Foundation

/// The last good stop list, in one atomic file beside `ShapeCache`'s: it is
/// always read and replaced whole, and needs no store migration. The file's
/// date is when its stops were last downloaded, so the two can't drift apart.
actor StopCache {
    private let file: URL?
    private var memory: (data: Data, downloadedAt: Date)?

    /// Kept in memory only without a `file`.
    init(file: URL?) {
        self.file = file
    }

    /// Empty when nothing is saved or the file can't be read.
    func read() -> [PlainStop] {
        let data = if let file {
            try? Data(contentsOf: file)
        } else {
            memory?.data
        }
        guard let data else { return [] }
        return (try? JSONDecoder().decode([PlainStop].self, from: data)) ?? []
    }

    func downloadedAt() -> Date? {
        guard let file else { return memory?.downloadedAt }
        return try? FileManager.default.attributesOfItem(atPath: file.path)[.modificationDate] as? Date
    }

    func write(_ stops: [PlainStop], downloadedAt: Date) {
        do {
            let data = try JSONEncoder().encode(stops)
            if let file {
                try data.write(to: file, options: .atomic)
            } else {
                memory = (data, downloadedAt)
            }
        } catch {
            Telemetry.report(error, "cache.stops")
            return
        }
        confirm(downloadedAt: downloadedAt)
    }

    /// The saved stops were downloaded again and are the same.
    func confirm(downloadedAt: Date) {
        if let file {
            try? FileManager.default.setAttributes([.modificationDate: downloadedAt], ofItemAtPath: file.path)
        } else {
            memory?.downloadedAt = downloadedAt
        }
    }
}
