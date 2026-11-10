import SwiftUI

/// Phone-style keypad for dialing a line: bare glyphs straight on the page, a
/// tile lighting up only under the finger. Digits in a 3-wide grid; the
/// non-digit prefixes Cluj uses (B, M, N, P, S) as a full-width row above. The
/// parent fires haptics off the query change.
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
                    ForEach(letterKeys, id: \.self) { letter in
                        key(letter)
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
        key("\(d)")
    }

    private func key(_ character: String) -> some View {
        DialKey(label: character) { onKey(character) }
            .accessibilityIdentifier("search_key_\(character)")
    }
}

/// One key: a bare glyph with a `systemFill` tile while pressed, no glyph dim.
/// Function keys (symbols) take the secondary colour so the digits stay loudest.
private struct DialKey: View {
    /// Key height — HIG's large control size, so the pad is easy to hit
    /// one-thumbed while still leaving the results list room.
    static let height: CGFloat = 52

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
            .font(.system(size: 26, weight: .medium, design: .rounded))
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
                    .fill(Color(.systemFill))
                    .opacity(configuration.isPressed ? 1 : 0)
            }
    }
}
