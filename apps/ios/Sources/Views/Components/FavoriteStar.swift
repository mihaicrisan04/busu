import SwiftUI

/// Five-point star with softly rounded points and corners — SF Symbols' `star`
/// is too sharp for the rounded design system. Android's `RoundedStar` draws the
/// same geometry.
struct RoundedStar: Shape {
    func path(in rect: CGRect) -> Path {
        // the star spans 2·sin72° = 1.902 radii across and 1 + cos36° = 1.809 tall
        let radius = min(rect.width / 1.902, rect.height / 1.809)
        let center = CGPoint(x: rect.midX, y: rect.midY + radius * 0.0955)
        let vertices = (0 ..< 10).map { index in
            let distance = index.isMultiple(of: 2) ? radius : radius * 0.5
            let angle = Double(index) * .pi / 5 - .pi / 2
            return CGPoint(x: center.x + distance * cos(angle), y: center.y + distance * sin(angle))
        }

        var path = Path()
        for (index, vertex) in vertices.enumerated() {
            let cut = radius * (index.isMultiple(of: 2) ? 0.28 : 0.07)
            let entry = point(from: vertex, toward: vertices[(index + 9) % 10], by: cut)
            let exit = point(from: vertex, toward: vertices[(index + 1) % 10], by: cut)
            if index == 0 {
                path.move(to: entry)
            } else {
                path.addLine(to: entry)
            }
            path.addQuadCurve(to: exit, control: vertex)
        }
        path.closeSubpath()
        return path
    }

    private func point(from start: CGPoint, toward end: CGPoint, by distance: CGFloat) -> CGPoint {
        let length = hypot(end.x - start.x, end.y - start.y)
        return CGPoint(
            x: start.x + (end.x - start.x) * distance / length,
            y: start.y + (end.y - start.y) * distance / length
        )
    }
}

/// The star the line and station sheets share: outlined in the sheet's tint,
/// filled yellow once starred. It sits on neutral grey, never on the line's
/// colour, so the yellow doesn't clash.
struct FavoriteStarGlyph: View {
    let isFavorite: Bool
    let outline: Color

    var body: some View {
        if isFavorite {
            RoundedStar()
                .fill(Color.yellow)
                .transition(.scale(scale: 0.8).combined(with: .opacity))
        } else {
            RoundedStar()
                .stroke(outline, style: StrokeStyle(lineWidth: 1.75, lineJoin: .round))
                .padding(1)
                .transition(.opacity)
        }
    }
}

/// The favourite star in a neutral grey circle, the line and station sheets'
/// one: outlined in the sheet's colour, yellow once starred.
struct FavoriteStarButton: View {
    let isFavorite: Bool
    let color: Color
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            FavoriteStarGlyph(isFavorite: isFavorite, outline: color)
                .modifier(SheetActionGlyph(color: color))
        }
        .sheetActionCircle()
        .accessibilityLabel(isFavorite ? "Remove favourite" : "Add favourite")
        .animation(DS.Motion.snappy, value: isFavorite)
        .sensoryFeedback(.selection, trigger: isFavorite)
    }
}

/// A sheet action's glyph: the sheet's colour, at a size that follows the text.
struct SheetActionGlyph: ViewModifier {
    let color: Color
    @ScaledMetric(relativeTo: .headline) private var size: CGFloat = 20

    func body(content: Content) -> some View {
        content
            .foregroundStyle(color)
            .frame(width: size, height: size)
    }
}

extension View {
    /// Neutral grey circles, like the sheet's close button: the glyphs carry
    /// the colour, and the favourite's yellow never sits on it.
    func sheetActionCircle() -> some View {
        buttonStyle(.bordered)
            .buttonBorderShape(.circle)
            .tint(Color(.systemGray))
            .font(.headline)
    }
}
