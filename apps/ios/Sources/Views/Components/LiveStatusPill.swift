import SwiftUI

/// The map's glass status pill for one non-running status ("Loading buses…",
/// "Buses are asleep", "Can't reach the server"): a title, and a detail line
/// under it so neither language truncates between the map controls.
struct LiveStatusPillLabel: View {
    let status: LiveStatus
    var firstDeparture: Departure?

    var body: some View {
        HStack(spacing: DS.Space.s) {
            glyph
            VStack(alignment: .leading, spacing: 0) {
                Text(title)
                    .font(.footnote.weight(.semibold))
                if let detail {
                    Text(detail)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .lineLimit(1)
        }
        .padding(.horizontal, DS.Space.card)
        .padding(.vertical, DS.Space.s)
        .modifier(GlassCapsule())
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private var glyph: some View {
        switch status {
        case .loading: ProgressView().controlSize(.mini)
        case .asleep: Image(systemName: "moon.zzz.fill")
        case .offline: Image(systemName: "wifi.slash")
        case .running: EmptyView()
        }
    }

    private var title: LocalizedStringKey {
        switch status {
        case .loading: "Loading buses…"
        case .asleep: "Buses are asleep"
        case .offline, .running: "Can’t reach the server"
        }
    }

    private var detail: LocalizedStringKey? {
        switch status {
        case .asleep: firstDeparture.map { "First one at \($0.text)" }
        case .offline: "Retrying…"
        case .loading, .running: nil
        }
    }
}
