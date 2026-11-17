import SwiftUI

/// The map's status pill for a station that opening it just put on the Lock
/// Screen, with the way to take it off.
struct LockScreenPill: View {
    static let lifetime: Duration = .seconds(5)

    let stationName: String
    let onTurnOff: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        TransientPill(lifetime: Self.lifetime, onDismiss: onDismiss) {
            LockScreenPillLabel(stationName: stationName, onTurnOff: onTurnOff)
        }
        .onAppear {
            AccessibilityNotification.Announcement(
                "\(String(localized: "On your Lock Screen")). \(stationName)"
            ).post()
        }
    }
}

/// The pill itself: the glass capsule of `LiveStatusPillLabel`, the station
/// under the title and "Turn off" at the end.
struct LockScreenPillLabel: View {
    let stationName: String
    let onTurnOff: () -> Void

    @State private var tapped = false

    var body: some View {
        HStack(spacing: DS.Space.s) {
            Image(systemName: "platter.filled.bottom.iphone")
                .foregroundStyle(Color.forRouteType(11))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                Text("On your Lock Screen")
                    .font(.footnote.weight(.bold))
                Text(stationName)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .lineLimit(1)
            .minimumScaleFactor(0.9)
            .accessibilityElement(children: .combine)
            Button("Turn off") {
                tapped.toggle()
                onTurnOff()
            }
            .font(.footnote.weight(.bold))
            .foregroundStyle(Color.forRouteType(11))
            .buttonStyle(.plain)
            .padding(.horizontal, DS.Space.s)
            .frame(minHeight: 36)
            .contentShape(.rect)
            .sensoryFeedback(.selection, trigger: tapped)
        }
        .padding(.leading, DS.Space.card)
        .padding(.trailing, DS.Space.xs)
        .padding(.vertical, DS.Space.xs)
        .contentShape(.capsule)
        .modifier(GlassCapsule())
    }
}
