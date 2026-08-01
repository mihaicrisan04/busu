import SwiftUI

/// Phone-style keypad for dialing a line. Digits in a 3-wide grid; the non-digit
/// prefixes Cluj uses (B, M, N, P, S) sit centered above. Big tap targets; the
/// parent fires haptics off the query change.
struct DialPad: View {
    let letterKeys: [String]
    let onKey: (String) -> Void
    let onDelete: () -> Void
    /// Tucks the pad away — the accessible counterpart to scroll-to-hide,
    /// occupying the otherwise empty bottom-left cell.
    let onDismiss: () -> Void

    var body: some View {
        VStack(spacing: 8) {
            if !letterKeys.isEmpty {
                // centered row — VStack's default alignment centers it against the
                // full-width digit grid below
                HStack(spacing: 8) {
                    ForEach(letterKeys, id: \.self) { key in
                        DialKey(label: key) { onKey(key) }
                            .frame(width: 52)
                    }
                }
            }
            // eager Grid, not LazyVGrid — the pad must animate in/out as one
            // unit; lazy cells pop in row by row mid-transition
            Grid(horizontalSpacing: 8, verticalSpacing: 8) {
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
                } else {
                    Text(label ?? "")
                }
            }
            .font(.system(size: 22, weight: .medium, design: .rounded))
            .foregroundStyle(.primary)
            .frame(maxWidth: .infinity)
            .frame(height: Self.height)
            // match the keypad's own background in every theme (they coincide in
            // light; this keeps dark just as clean instead of standing out)
            .background(Color(.systemGroupedBackground), in: .rect(cornerRadius: 14))
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}
