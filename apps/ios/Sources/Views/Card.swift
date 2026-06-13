import SwiftUI
import UIKit

/// Bevel-style nested container: a content panel inset inside a slightly darker
/// frame whose padding reads as a soft border. The frame is always a notch
/// *darker* than the interior in both light and dark, so it stays visible
/// without being heavy. Use `Card { … }` or `someView.card()`.
struct Card<Content: View>: View {
    var padding: CGFloat = 14
    var shadow: Bool = false
    @ViewBuilder var content: Content

    var body: some View {
        content
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(padding)
            .background(Color.cardInterior, in: .rect(cornerRadius: 17))
            .padding(4) // the darker frame shows through here as a soft border
            .background(Color.cardBorder, in: .rect(cornerRadius: 21))
            .shadow(color: shadow ? .black.opacity(0.06) : .clear,
                    radius: shadow ? 8 : 0, y: shadow ? 2 : 0)
    }
}

extension View {
    /// Wrap any view in a `Card`.
    func card(padding: CGFloat = 14, shadow: Bool = false) -> some View {
        Card(padding: padding, shadow: shadow) { self }
    }
}

extension Color {
    /// Card content surface — white in light, ~#1C1C1E in dark.
    static let cardInterior = Color(UIColor { trait in
        trait.userInterfaceStyle == .dark
            ? UIColor(white: 0.11, alpha: 1)
            : .white
    })

    /// Card frame/border — always a notch darker than `cardInterior`: a faint
    /// grey in light, near-black in dark.
    static let cardBorder = Color(UIColor { trait in
        trait.userInterfaceStyle == .dark
            ? UIColor(white: 0.045, alpha: 1)
            : UIColor(white: 0.93, alpha: 1)
    })
}
