import Testing
import WidgetKit
@testable import Busu

/// Android runs the same cases (`WidgetCensusTest.kt`).
struct WidgetCensusTests {
    @Test func countsEveryWidgetAndListsEachKindAndFamilyOnce() {
        let census = WidgetCensus(
            widgets: [
                ("StationWidget", .systemSmall),
                ("TerminalWidget", .accessoryCircular),
                ("StationWidget", .systemSmall),
            ],
            liveActivityActive: true
        )
        #expect(census.properties["widgets_installed"] as? Int == 3)
        #expect(census.properties["widget_kinds"] as? [String] == ["station", "terminal"])
        #expect(census.properties["widget_families"] as? [String] == ["accessoryCircular", "systemSmall"])
        #expect(census.properties["live_activity_active"] as? Bool == true)
    }

    @Test func noWidgetsIsZeroNotMissing() {
        let census = WidgetCensus(widgets: [], liveActivityActive: false)
        #expect(census.properties["widgets_installed"] as? Int == 0)
        #expect(census.properties["widget_kinds"] as? [String] == [])
        #expect(census.properties["live_activity_active"] as? Bool == false)
    }

    /// The kinds in `BusuWidgets.swift`, named like Android's `BusuWidget` entries.
    @Test func kindsUseAndroidsNames() {
        let kinds = ["TerminalWidget", "LineWidget", "TwoLinesWidget", "FourLinesWidget", "StationWidget"]
        #expect(kinds.map(WidgetCensus.sharedName) == ["terminal", "line", "two_lines", "four_lines", "station"])
    }
}
