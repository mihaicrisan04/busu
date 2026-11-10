import SwiftUI

/// The route identity, Transit-style: the line's short name as a large coloured
/// bold-rounded number (replaces the old purple filled badge).
struct LineNumber: View {
    let shortName: String
    let color: Color
    var size: CGFloat = 34

    var body: some View {
        Text(shortName)
            .font(Self.font(size: size))
            .foregroundStyle(color)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
    }

    static func font(size: CGFloat) -> Font {
        .system(size: size, weight: .heavy, design: .rounded)
    }
}

/// A compact "shine" chip — a bus glyph + the line number on a route-tinted lit
/// card. Inline line identity for lead-in subtitles (e.g. the timetable header).
struct LineChip: View {
    let shortName: String
    let color: Color
    let routeType: Int

    /// Tram gets the tram glyph; trolleybus + bus share the bus glyph (no distinct
    /// SF Symbol for a trolleybus). Mirrors the app's other mode→icon mappings.
    private var icon: String {
        routeType == 0 ? "tram" : "bus"
    }

    var body: some View {
        HStack(spacing: 4) {
            Image(systemName: icon)
                .font(.caption2.weight(.bold))
            Text(shortName)
                .font(.subheadline.weight(.heavy))
                .monospacedDigit()
        }
        .foregroundStyle(color)
        .padding(.horizontal, DS.Space.s)
        .padding(.vertical, 3)
        .background(color.opacity(0.14), in: .rect(cornerRadius: DS.Radii.pill))
        .litCard(cornerRadius: DS.Radii.pill)
        .accessibilityLabel("Line \(shortName)")
    }
}

/// Premium tappable line card — coloured number + long name on a lit surface.
/// The Transit-style replacement for the dense badge grid.
struct LineCard: View {
    let route: Route
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: DS.Space.card) {
                LineNumber(shortName: route.shortName, color: route.color, size: 28)
                    .frame(width: 64, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    Text(route.longName)
                        .font(.headline)
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Text(route.typeLabel)
                        .font(.caption)
                        .fontDesign(.default)
                        .foregroundStyle(.secondary)
                }
                Spacer(minLength: DS.Space.s)
                Image(systemName: "chevron.right")
                    .font(.footnote.weight(.bold))
                    .foregroundStyle(.tertiary)
            }
            .padding(.horizontal, DS.Space.card)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Line \(route.shortName), \(route.longName)")
        .accessibilityIdentifier("line_card_\(route.shortName)")
    }
}
