import SwiftUI
import WidgetKit

/// One provider for every widget kind: the intent says which lines and
/// terminals, the family how many rows. Entries are precomputed from the saved
/// timetable, one per moment a board changes, so a widget never needs a reload
/// to stay current.
struct BoardProvider<Configuration: BoardIntent>: AppIntentTimelineProvider {
    /// How far ahead one timeline reaches before WidgetKit asks for the next.
    static var horizon: TimeInterval {
        6 * 60 * 60
    }

    func placeholder(in context: Context) -> BoardEntry {
        BoardEntry(sources: BoardSource.samples(shape: Configuration.sampleShape), at: Date(), family: context.family)
    }

    func snapshot(for configuration: Configuration, in context: Context) async -> BoardEntry {
        let entry = timeline(for: configuration, family: context.family, now: Date()).entries[0]
        if case .lines = entry.content {
            return entry
        }
        return placeholder(in: context)
    }

    func timeline(for configuration: Configuration, in context: Context) async -> Timeline<BoardEntry> {
        timeline(for: configuration, family: context.family, now: Date())
    }

    private func timeline(for configuration: Configuration, family: WidgetFamily, now: Date) -> Timeline<BoardEntry> {
        guard let timetable = WidgetTimetableStore.load() else {
            return Timeline(entries: [BoardEntry(date: now, content: .openApp)], policy: .never)
        }
        let sources = configuration.sources(in: timetable)
        guard !sources.isEmpty else {
            return Timeline(entries: [BoardEntry(date: now, content: .chooseLine)], policy: .never)
        }
        let end = now.addingTimeInterval(Self.horizon)
        let changes = Set(sources.flatMap { source in
            source.terminals.flatMap { DepartureBoard.changes(for: $0, from: now, to: end) }
        })
        let dates = [now] + changes.sorted().prefix(240)
        let entries = dates.map { BoardEntry(sources: sources, at: $0, family: family) }
        return Timeline(entries: entries, policy: .after(dates.last ?? end))
    }
}

/// The board inside the widget chrome: the family from the environment and the
/// system background behind it.
struct BoardWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: BoardEntry

    var body: some View {
        BoardView(entry: entry, family: family)
            .containerBackground(.background, for: .widget)
    }
}
