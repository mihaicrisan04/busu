import SwiftUI

/// The station widget as it sits on the Home Screen, drawn by the widget's own
/// boards from a sample: the gift page, What's New and the paywall. Decorative,
/// and no shadow of its own: each caller adds the one its art needs.
struct StationWidgetPreview: View {
    enum Size { case medium, large }

    var size = Size.medium
    var station = StationWidgetSample.unirii
    /// Nil draws it at its own points (`points(size)`). Narrower, it's the
    /// widget on a smaller iPhone: the card shrinks, the type keeps its size.
    /// Wider, the whole card scales up, so callers don't need scaleEffect + frame.
    var width: CGFloat?

    /// The widget's size on a 440 pt wide iPhone: medium 364 × 170, large 364 × 382.
    static func points(_ size: Size) -> CGSize {
        switch size {
        case .medium: CGSize(width: 364, height: 170)
        case .large: CGSize(width: 364, height: 382)
        }
    }

    var body: some View {
        let points = Self.points(size)
        let width = width ?? points.width
        let scale = max(width / points.width, 1)
        let card = CGSize(width: width / scale, height: width / scale * points.height / points.width)
        board
            .widgetCard(width: card.width, height: card.height)
            .scaleEffect(scale, anchor: .topLeading)
            .frame(width: card.width * scale, height: card.height * scale, alignment: .topLeading)
            .accessibilityHidden(true)
    }

    @ViewBuilder
    private var board: some View {
        switch size {
        case .medium:
            StationColumnsBoard(
                name: station.name,
                rows: Array(station.rows.prefix(3)),
                updatedAt: station.updatedAt,
                fillsHeight: true
            ) {
                StationRefreshGlyph()
            }
        case .large:
            StationRowsBoard(name: station.name, rows: station.rows, updatedAt: station.updatedAt) {
                StationRefreshGlyph()
            }
        }
    }
}

extension View {
    /// A Home Screen widget's card: the system's inset, the card fill and the
    /// widget corner, at the widget's size.
    func widgetCard(width: CGFloat, height: CGFloat) -> some View {
        padding(DS.Space.l)
            .frame(width: width, height: height)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.widget, style: .continuous))
    }

    /// A widget's soft lift off the wallpaper: a contact shadow and a wide one.
    func widgetShadow() -> some View {
        shadow(color: .black.opacity(0.06), radius: 1, y: 1)
            .shadow(color: .black.opacity(0.08), radius: 14, y: 10)
    }
}
