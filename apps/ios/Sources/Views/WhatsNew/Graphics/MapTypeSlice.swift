import SwiftUI

/// Item 2 of 1.4: the map by Piața Mihai Viteazu, its map type and locate
/// buttons top right, the map type sheet floating over it, map all around.
/// On the beat Traffic is picked and the map behind turns to traffic.
struct MapTypeSlice: View {
    let beat: Bool

    /// The sheet laid out as wide as on a phone, then shrunk whole to
    /// `shownWidth`: centred, it clears the buttons and leaves map all around.
    private static let sheetWidth: CGFloat = 352
    private static let shownWidth: CGFloat = 236
    private static let inset = DS.Space.m

    @State private var sheetHeight: CGFloat?

    private var scale: CGFloat {
        let fit = Self.shownWidth / Self.sheetWidth
        guard let sheetHeight, sheetHeight > 0 else { return fit }
        return min(fit, (WhatsNewGraphic.canvas.height - DS.Space.xl - Self.inset) / sheetHeight)
    }

    var body: some View {
        WhatsNewMapStill(
            centring: WhatsNewSamples.trafficCoordinate, at: CGPoint(x: 160, y: 56), showsTraffic: beat
        ) { _ in
            MapControls()
                .fixedSize()
                .padding(.top, DS.Space.s)
                .padding(.trailing, DS.Space.l)
                .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height, alignment: .topTrailing)
        }
        .overlay(alignment: .bottom) {
            sheet
                .scaleEffect(scale, anchor: .bottom)
                .padding(.bottom, Self.inset)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height)
    }

    private var sheet: some View {
        MapTypePicker(selection: beat ? .traffic : .simple, onPick: { _ in }, onClose: {})
            .frame(width: Self.sheetWidth)
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { sheetHeight = $0 }
            .background(Color(.systemGroupedBackground))
            .clipShape(.rect(cornerRadius: WhatsNewGraphic.sheetRadius, style: .continuous))
            .shadow(color: .black.opacity(0.12), radius: 12, y: 2)
    }
}

/// The live map's controls capsule: map type, then locate.
private struct MapControls: UIViewRepresentable {
    func makeUIView(context _: Context) -> MapControlCapsule {
        MapControlCapsule(buttons: [MapControlCapsule.mapTypeButton(), MapControlCapsule.locationButton()])
    }

    func updateUIView(_: MapControlCapsule, context _: Context) {}

    func sizeThatFits(_: ProposedViewSize, uiView: MapControlCapsule, context _: Context) -> CGSize? {
        uiView.systemLayoutSizeFitting(UIView.layoutFittingCompressedSize)
    }
}
