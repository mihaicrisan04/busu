import SwiftUI

extension View {
    /// Sizes the sheet this content fills to the content's own height, so the
    /// sheet ends where the content's own bottom padding does. On iOS 26 a
    /// height under `.large` floats like the station sheet's first height
    /// (inset 8 pt, device-concentric, no shadow); earlier it's the
    /// edge-attached sheet at that height. Taller than the screen, it stops at
    /// `.large` and scrolls.
    func fittedSheetDetent() -> some View {
        modifier(FittedSheetDetent())
    }
}

/// A `.height` detent is laid out `detent + bottomInset` tall. iOS 26's floating
/// sheet clears the home indicator, so the content runs into the inset too; the
/// edge-attached sheet before it leaves the inset to the home indicator.
private struct FittedSheetDetent: ViewModifier {
    @State private var height: CGFloat?
    @State private var bottomInset: CGFloat = 0

    func body(content: Content) -> some View {
        ScrollView {
            content
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0.rounded(.up) }
        }
        .scrollBounceBehavior(.basedOnSize)
        .ignoresSafeArea(.container, edges: Self.usesBottomInset ? .bottom : [])
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: { bottomInset = $0 }
        .presentationDetents([detent])
    }

    /// A height detent above the screen's is held at `.large` by the system.
    private var detent: PresentationDetent {
        guard let height else { return .medium }
        return .height(Self.usesBottomInset ? height - bottomInset : height)
    }

    private static var usesBottomInset: Bool {
        if #available(iOS 26, *) {
            true
        } else {
            false
        }
    }
}
