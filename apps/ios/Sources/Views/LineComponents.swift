import SwiftUI

/// The route identity, Transit-style: the line's short name as a large coloured
/// bold-rounded number (replaces the old purple filled badge).
struct LineNumber: View {
    let shortName: String
    let color: Color
    var size: CGFloat = 34

    var body: some View {
        Text(shortName)
            .font(.system(size: size, weight: .heavy, design: .rounded))
            .foregroundStyle(color)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
    }
}

/// Small line pill — the line number on its colour, for inline use (stop rows).
struct LineChip: View {
    let shortName: String
    let color: Color

    var body: some View {
        Text(shortName)
            .font(.caption2.weight(.heavy))
            .foregroundStyle(.white)
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(color, in: .capsule)
    }
}

/// Premium tappable line card — coloured number + long name on a lit surface.
/// The Transit-style replacement for the dense badge grid.
struct LineCard: View {
    let route: LocalRoute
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
    }
}
