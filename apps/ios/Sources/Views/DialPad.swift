import SwiftUI

/// Phone-style keypad for dialing a line: filled keys straight on the page, the
/// way the Phone and passcode pads do it. Digits in a 3-wide grid; the non-digit
/// prefixes Cluj uses (B, M, N, P, S) as a full-width row above. The parent
/// fires haptics off the query change.
struct DialPad: View {
    let letterKeys: [String]
    let onKey: (String) -> Void
    let onDelete: () -> Void
    /// Tucks the pad away — the accessible counterpart to scroll-to-hide,
    /// occupying the otherwise empty bottom-left cell.
    let onDismiss: () -> Void

    private let gap = DS.Space.s

    var body: some View {
        VStack(spacing: gap) {
            if !letterKeys.isEmpty {
                HStack(spacing: gap) {
                    ForEach(letterKeys, id: \.self) { key in
                        DialKey(label: key) { onKey(key) }
                    }
                }
            }
            // eager Grid, not LazyVGrid — the pad must animate in/out as one
            // unit; lazy cells pop in row by row mid-transition
            Grid(horizontalSpacing: gap, verticalSpacing: gap) {
                GridRow { digit(1); digit(2); digit(3) }
                GridRow { digit(4); digit(5); digit(6) }
                GridRow { digit(7); digit(8); digit(9) }
                GridRow {
                    DialKey(systemImage: "chevron.down", action: onDismiss)
                        .accessibilityLabel("Hide keypad")
                    digit(0)
                    DialKey(systemImage: "delete.left", action: onDelete)
                        .accessibilityLabel("Delete")
                }
            }
        }
    }

    private func digit(_ d: Int) -> some View {
        DialKey(label: "\(d)") { onKey("\(d)") }
    }
}

/// One key: a card-coloured tile that darkens under the finger, no glyph dim.
/// Function keys (glyphs) take the secondary colour so the digits stay loudest.
private struct DialKey: View {
    /// Compact key height — the dial stays one-thumb friendly while leaving the
    /// results list meaningfully more room.
    static let height: CGFloat = 46

    var label: String?
    var systemImage: String?
    let action: () -> Void

    init(label: String? = nil, systemImage: String? = nil, action: @escaping () -> Void) {
        self.label = label
        self.systemImage = systemImage
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Group {
                if let systemImage {
                    Image(systemName: systemImage)
                        .foregroundStyle(.secondary)
                } else {
                    Text(label ?? "")
                        .foregroundStyle(.primary)
                }
            }
            .font(.system(size: 22, weight: .medium, design: .rounded))
            .frame(maxWidth: .infinity)
            .frame(height: Self.height)
            .contentShape(.rect)
        }
        .buttonStyle(DialKeyStyle())
    }
}

private struct DialKeyStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background {
                RoundedRectangle(cornerRadius: DS.Radii.badge)
                    .fill(Color.cardInterior)
                    .overlay {
                        RoundedRectangle(cornerRadius: DS.Radii.badge)
                            .fill(Color(.systemFill))
                            .opacity(configuration.isPressed ? 1 : 0)
                    }
            }
    }
}
