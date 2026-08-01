import SwiftUI

/// Phone-style keypad for dialing a line. Digits in a 3-wide grid; the non-digit
/// prefixes Cluj uses (B, M, N, P, S) sit centered above. Big tap targets; the
/// parent fires haptics off the query change.
struct DialPad: View {
    let letterKeys: [String]
    let onKey: (String) -> Void
    let onDelete: () -> Void

    private let columns = Array(repeating: GridItem(.flexible(), spacing: 8), count: 3)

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
            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(1 ... 9, id: \.self) { digit in
                    DialKey(label: "\(digit)") { onKey("\(digit)") }
                }
                Color.clear.frame(height: DialKey.height)
                DialKey(label: "0") { onKey("0") }
                DialKey(systemImage: "delete.left", action: onDelete)
                    .accessibilityLabel("Delete")
            }
        }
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
