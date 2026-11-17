import SwiftUI

/// The one loading placeholder: a flat block, a fainter cousin of the stamp tone,
/// kept translucent so it sits right on the grouped background and on cards alike.
/// No border, no shadow, no shimmer. A capsule unless given a corner radius.
struct SkeletonBlock: View {
    var cornerRadius: CGFloat?

    var body: some View {
        if let cornerRadius {
            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous).fill(Color.skeletonFill)
        } else {
            Capsule().fill(Color.skeletonFill)
        }
    }
}

/// Stands in for one line of `font` text: reserves the real line height and
/// centres a `height`-tall bar in it, `width` points wide or `fraction` of the space.
struct SkeletonText: View {
    let font: Font
    let height: CGFloat
    var fraction: CGFloat = 1
    var width: CGFloat?
    var cornerRadius: CGFloat?

    var body: some View {
        Text(verbatim: " ")
            .font(font)
            .hidden()
            .frame(maxWidth: width ?? .infinity, alignment: .leading)
            .overlay(alignment: .leading) {
                if let width {
                    bar.frame(width: width)
                } else {
                    GeometryReader { geo in
                        bar.frame(width: geo.size.width * fraction).frame(maxHeight: .infinity)
                    }
                }
            }
    }

    private var bar: some View {
        SkeletonBlock(cornerRadius: cornerRadius).frame(height: height)
    }
}

/// The line-number slot: a chip-shaped block at the number's cap height, its
/// width varying by `index` the way short names do ("4", "25", "101").
struct SkeletonLineNumber: View {
    let size: CGFloat
    let index: Int

    private static let widths: [CGFloat] = [2.0, 2.4, 1.7, 2.0, 1.3, 2.4, 1.7]

    var body: some View {
        let capHeight = (size * 0.7).rounded()
        SkeletonText(
            font: LineNumber.font(size: size),
            height: capHeight,
            width: capHeight * Self.widths[abs(index) % Self.widths.count],
            cornerRadius: capHeight / 3
        )
    }
}

/// Skeleton rows that fade in once, each `Skeleton.stagger` after the one
/// above (all together under Reduce Motion), hidden from VoiceOver.
struct SkeletonRows<Row: View>: View {
    let count: Int
    /// Off where something else already brings the rows in, like a sheet rising.
    var fadesIn = true
    @ViewBuilder let row: (Int) -> Row

    @State private var revealed = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ForEach(0 ..< count, id: \.self) { index in
            row(index)
                .opacity(revealed || !fadesIn ? 1 : 0)
                .animation(
                    .easeOut(duration: Skeleton.fade).delay(reduceMotion ? 0 : Double(min(index, 12)) * Skeleton.stagger),
                    value: revealed
                )
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .onAppear { revealed = true }
    }
}

enum Skeleton {
    static let fade: Double = 0.26
    static let stagger: Double = 0.035
    /// Swaps skeletons for real content.
    static let crossfade: Animation = .easeInOut(duration: 0.3)

    /// Bar widths, as fractions of the text column, cycled so rows don't repeat.
    private static let widths: [CGFloat] = [0.62, 0.48, 0.71, 0.55, 0.66, 0.43, 0.58, 0.74, 0.51]

    /// Row `index`'s bar width; a different `line` in the same row lands elsewhere in the cycle.
    static func width(_ index: Int, line: Int = 0) -> CGFloat {
        widths[(abs(index) + line * 4) % widths.count]
    }
}

extension Color {
    static let skeletonFill = Color(UIColor { $0.userInterfaceStyle == .dark
            ? .white.withAlphaComponent(0.07)
            : .black.withAlphaComponent(0.06)
    })
}
