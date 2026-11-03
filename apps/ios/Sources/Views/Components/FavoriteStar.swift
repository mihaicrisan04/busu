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

/// Favourite toggle: a rounded star, outlined when off and filled yellow when
/// on. `.bare` ships; `.chip` and `.capsule` stay for comparing on device.
struct FavoriteStarButton: View {
    enum Style { case bare, chip, capsule }

    let isFavorite: Bool
    var style: Style = .bare
    let action: () -> Void

    private static let hitTarget: CGFloat = 44

    var body: some View {
        Button(action: action) {
            label
                .frame(minWidth: Self.hitTarget, minHeight: Self.hitTarget)
                .contentShape(.rect)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityLabel(isFavorite ? "Remove favourite" : "Add favourite")
        .animation(DS.Motion.snappy, value: isFavorite)
        .sensoryFeedback(.selection, trigger: isFavorite)
    }

    @ViewBuilder
    private var label: some View {
        switch style {
        case .bare:
            star(size: 24)
        case .chip:
            star(size: 20)
                .frame(width: 36, height: 36)
                .background(Color(.tertiarySystemFill), in: .circle)
        case .capsule:
            HStack(spacing: DS.Space.xs) {
                star(size: 16)
                Text("Favourite")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(isFavorite ? .primary : .secondary)
            }
            .padding(.horizontal, DS.Space.m)
            .frame(height: 32)
            .background(Color(.tertiarySystemFill), in: .capsule)
        }
    }

    /// Filled and outlined are two separate single-layer shapes (never a fill
    /// plus a stroke on one), so the star can't show a seam on a glass detent.
    private func star(size: CGFloat) -> some View {
        ZStack {
            if isFavorite {
                RoundedStar()
                    .fill(Color.yellow)
                    .frame(width: size + Self.outline, height: size + Self.outline)
                    .transition(.scale(scale: 0.8).combined(with: .opacity))
            } else {
                RoundedStar()
                    .stroke(Color(.systemGray), style: StrokeStyle(lineWidth: Self.outline, lineJoin: .round))
                    .frame(width: size, height: size)
                    .transition(.opacity)
            }
        }
        .frame(width: size + Self.outline, height: size + Self.outline)
    }

    private static let outline: CGFloat = 1.75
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

/// The favourite star as a sheet-header glass button, beside `HeaderGlassButton`.
struct HeaderStarButton: View {
    let isFavorite: Bool
    let action: () -> Void

    private static let size: CGFloat = 19

    var body: some View {
        Button(action: action) {
            FavoriteStarGlyph(isFavorite: isFavorite, outline: .primary)
                .frame(width: Self.size, height: Self.size)
                .frame(width: 30, height: 30)
        }
        .glassCircleButton()
        .accessibilityLabel(isFavorite ? "Remove favourite" : "Add favourite")
        .animation(DS.Motion.snappy, value: isFavorite)
        .sensoryFeedback(.selection, trigger: isFavorite)
    }
}

#Preview("Favourite star variants") {
    @Previewable @State var isFavorite = false
    VStack(alignment: .leading, spacing: DS.Space.xl) {
        ForEach([FavoriteStarButton.Style.bare, .chip, .capsule], id: \.self) { style in
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: DS.Space.xs) {
                    Text("Timetable").dsSectionTitle()
                    Text(verbatim: "The next 25 leaves at:")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                FavoriteStarButton(isFavorite: isFavorite, style: style) { isFavorite.toggle() }
            }
        }
        HStack(spacing: DS.Space.l) {
            RoundedStar().fill(.yellow).frame(width: 64, height: 64)
            RoundedStar().stroke(.secondary, style: StrokeStyle(lineWidth: 2, lineJoin: .round))
                .frame(width: 64, height: 64)
            Image(systemName: "star.fill").font(.system(size: 54)).foregroundStyle(.yellow)
        }
    }
    .padding()
    .background(Color(.systemGroupedBackground))
    .fontDesign(.rounded)
}
