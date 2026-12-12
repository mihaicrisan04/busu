import SwiftUI

/// The open line's tapped stop on the map: the pin grown into a glass capsule,
/// a line-coloured circle with the stop glyph, then the stop's name and, while
/// a live bus is still headed there, the minutes until it arrives. `flipped`
/// puts the circle on the trailing end. A tap opens the stop.
struct RouteStopLabel: View {
    /// The stop glyph, on the pin and on the circle it grows into.
    static let glyph = "door.garage.open"
    static let circleSize: CGFloat = 26
    /// From the capsule's circle end to the circle's centre.
    static let circleInset = DS.Space.xs + circleSize / 2

    let name: String
    let minutes: Int?
    let color: Color
    var flipped = false
    let onOpen: () -> Void

    var body: some View {
        Button(action: onOpen) {
            HStack(spacing: DS.Space.s) {
                if flipped {
                    RouteStopText(name: name, minutes: minutes)
                    circle
                } else {
                    circle
                    RouteStopText(name: name, minutes: minutes)
                }
            }
            .padding(flipped ? .trailing : .leading, DS.Space.xs)
            .padding(flipped ? .leading : .trailing, DS.Space.m)
            .padding(.vertical, DS.Space.xs)
            .modifier(GlassCapsule())
        }
        .buttonStyle(.plain)
        .fontDesign(.rounded)
        .animation(DS.Motion.snappy, value: minutes)
        .accessibilityLabel(spokenLabel)
        .accessibilityHint(Text("Opens the stop"))
    }

    /// "Name, 5 minutes": the dot and `5m` read badly aloud.
    private var spokenLabel: String {
        guard let minutes else { return name }
        return "\(name), \(StationCountdown.When.minutes(minutes).spoken)"
    }

    private var circle: some View {
        Image(systemName: Self.glyph)
            .font(.system(size: 13, weight: .bold))
            .foregroundStyle(.white)
            .frame(width: Self.circleSize, height: Self.circleSize)
            .background(color, in: .circle)
            .accessibilityHidden(true)
    }
}

/// A stop's name and, when given, `· 5m` after it.
private struct RouteStopText: View {
    let name: String
    let minutes: Int?

    var body: some View {
        HStack(spacing: 5) {
            Text(name)
                .font(.subheadline.weight(.semibold))
            if let minutes {
                Text(verbatim: "·")
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(.secondary)
                Text(minutes.shortMinutes)
                    .font(.subheadline.weight(.heavy))
                    .monospacedDigit()
                    .contentTransition(.numericText(value: Double(minutes)))
            }
        }
        .lineLimit(1)
        .foregroundStyle(.primary)
    }
}
