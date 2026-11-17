import SwiftUI

/// The Friday announcement in the map's status slot: rides are free today.
struct VinereaVerdePill: View {
    static let lifetime: Duration = .seconds(5)

    let onDismiss: () -> Void

    var body: some View {
        TransientPill(lifetime: Self.lifetime, onDismiss: onDismiss) {
            VinereaVerdePillLabel()
        }
        .accessibilityAddTraits(.isButton)
        .accessibilityAction { onDismiss() }
        .onAppear {
            AccessibilityNotification.Announcement(
                "\(String(localized: "Vinerea Verde")). \(String(localized: "Public transport is free today"))"
            ).post()
        }
    }
}

/// The pill itself: the same glass capsule as `LiveStatusPillLabel`, with a
/// close glyph. The whole pill is the tap target, so the glyph's column only
/// needs to read as one.
struct VinereaVerdePillLabel: View {
    var body: some View {
        HStack(spacing: DS.Space.s) {
            Image(systemName: "leaf.fill")
                .foregroundStyle(.green)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                Text("Vinerea Verde")
                    .font(.footnote.weight(.bold))
                Text("Public transport is free today")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .lineLimit(1)
            // the Romanian detail is a near fit between the map controls on 390pt phones
            .minimumScaleFactor(0.9)
            Image(systemName: "xmark")
                .font(.caption2.weight(.bold))
                .foregroundStyle(.secondary)
                .frame(width: 32)
                .accessibilityLabel("Close")
        }
        .padding(.leading, DS.Space.card)
        .padding(.vertical, DS.Space.s)
        .contentShape(.capsule)
        .modifier(GlassCapsule())
        .accessibilityElement(children: .combine)
    }
}
