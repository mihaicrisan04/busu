import WidgetKit

/// The Busu widgets on the phone's screens and whether a Live Activity is
/// running, as the analytics super properties every event carries (BUSU-186).
/// `widget_kinds` uses Android's names (`station`, `two_lines`), so one
/// breakdown covers both apps; the family is iOS's alone.
struct WidgetCensus {
    let kinds: [String]
    let families: [String]
    let liveActivityActive: Bool

    init(widgets: [(kind: String, family: WidgetFamily)], liveActivityActive: Bool) {
        kinds = widgets.map { Self.sharedName(ofKind: $0.kind) }
        families = widgets.map { "\($0.family)" }
        self.liveActivityActive = liveActivityActive
    }

    var properties: [String: Any] {
        [
            "widgets_installed": kinds.count,
            "widget_kinds": Set(kinds).sorted(),
            "widget_families": Set(families).sorted(),
            "live_activity_active": liveActivityActive
        ]
    }

    static func current() async -> WidgetCensus? {
        guard let placed = try? await WidgetCenter.shared.currentConfigurations() else { return nil }
        return await WidgetCensus(
            widgets: placed.map { ($0.kind, $0.family) },
            liveActivityActive: LiveActivityController.isAnyRunning
        )
    }

    /// `TwoLinesWidget` → `two_lines`.
    static func sharedName(ofKind kind: String) -> String {
        let base = kind.hasSuffix("Widget") ? kind.dropLast("Widget".count) : Substring(kind)
        return base.reduce(into: "") { name, letter in
            if letter.isUppercase, !name.isEmpty {
                name += "_"
            }
            name += letter.lowercased()
        }
    }
}
