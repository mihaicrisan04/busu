import SwiftUI
import WidgetKit

@main
struct BusuWidgets: WidgetBundle {
    var body: some Widget {
        TerminalWidget()
        LineWidget()
        TwoLinesWidget()
        FourLinesWidget()
        StationWidget()
        FollowLiveActivity()
        StationWatchLiveActivity()
    }
}

/// One line from one terminal: the small home-screen widget and the lock screen.
struct TerminalWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: "TerminalWidget", intent: TerminalWidgetIntent.self, provider: BoardProvider<TerminalWidgetIntent>()
        ) { BoardWidgetView(entry: $0) }
            .configurationDisplayName("Line")
            .description("Departures of a line from the terminal you pick.")
            .supportedFamilies([.systemSmall, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

/// One line from both terminals, side by side.
struct LineWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: "LineWidget", intent: LineWidgetIntent.self, provider: BoardProvider<LineWidgetIntent>()
        ) { BoardWidgetView(entry: $0) }
            .configurationDisplayName("Line, both terminals")
            .description("Departures of a line from both terminals.")
            .supportedFamilies([.systemMedium, .systemLarge])
    }
}

/// Two lines, both terminals each: four columns, short or tall.
struct TwoLinesWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: "TwoLinesWidget", intent: TwoLinesWidgetIntent.self, provider: BoardProvider<TwoLinesWidgetIntent>()
        ) { BoardWidgetView(entry: $0) }
            .configurationDisplayName("Two lines")
            .description("Departures of two lines from both terminals.")
            .supportedFamilies([.systemMedium, .systemLarge])
    }
}

/// Four lines, both terminals each, in a two-by-two grid.
struct FourLinesWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: "FourLinesWidget",
            intent: FourLinesWidgetIntent.self,
            provider: BoardProvider<FourLinesWidgetIntent>()
        ) { BoardWidgetView(entry: $0) }
            .configurationDisplayName("Four lines")
            .description("Departures of four lines from both terminals.")
            .supportedFamilies([.systemLarge])
    }
}
