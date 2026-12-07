import SwiftUI
import WidgetKit

/// One provider for every widget kind: the intent says which lines and
/// terminals, the family how many rows. Entries are precomputed from the saved
/// timetable, one per moment a board changes, so a widget never needs a reload
/// to stay current. After the Busu+ gift a widget without Busu+ shows its
/// setup locked, from the entry where access ends.
struct BoardProvider<Configuration: BoardIntent>: AppIntentTimelineProvider {
    /// How far ahead one timeline reaches before WidgetKit asks for the next.
    static var horizon: TimeInterval {
        6 * 60 * 60
    }

    func placeholder(in context: Context) -> BoardEntry {
        BoardEntry(sources: BoardSource.samples(shape: Configuration.sampleShape), at: Date(), family: context.family)
    }

    func snapshot(for configuration: Configuration, in context: Context) async -> BoardEntry {
        let entry = await timeline(for: configuration, in: context).entries[0]
        switch entry.content {
        case .lines: return entry
        case .locked where !context.isPreview: return entry
        default: return placeholder(in: context)
        }
    }

    func timeline(for configuration: Configuration, in context: Context) async -> Timeline<BoardEntry> {
        let now = Date()
        return timeline(for: configuration, family: context.family, now: now, gate: await PlusGate.current(at: now))
    }

    private func timeline(
        for configuration: Configuration, family: WidgetFamily, now: Date, gate: PlusGate
    ) -> Timeline<BoardEntry> {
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
        let dates = gate.entryDates([now] + changes.sorted().prefix(240))
        let entries = BoardEntry.entries(sources: sources, dates: dates, family: family, gate: gate)
        return Timeline(entries: entries, policy: .after(dates.dropFirst().last ?? end))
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
            .widgetURL(isLocked ? PlusLink.url(page: .widgets, trigger: .widget) : StationLink.widget)
    }

    private var isLocked: Bool {
        if case .locked = entry.content {
            return true
        }
        return false
    }
}
