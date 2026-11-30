import SwiftUI

extension View {
    /// The Add a widget guide as a card sliding up over this sheet, under a
    /// scrim, so What's New stays where it is. The sheet's own corners clip
    /// the card's bottom. Close, the scrim or a pull down puts it away.
    /// VoiceOver stays inside the card (`isModal`). Don't wrap the sheet in
    /// `accessibilityHidden(isPresented)`: the outermost value wins, so its
    /// `false` would bring the sheet's decorative graphics back.
    func whatsNewGuideCard(isPresented: Bool, onClose: @escaping () -> Void) -> some View {
        modifier(WhatsNewGuideLayer(isPresented: isPresented, onClose: onClose))
    }
}

private struct WhatsNewGuideLayer: ViewModifier {
    let isPresented: Bool
    let onClose: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    /// Room left above the card, so the sheet's title shows under the scrim.
    private static let topGap: CGFloat = 88

    private static var bottomEdge: Edge.Set {
        if #available(iOS 26, *) {
            .bottom
        } else {
            []
        }
    }

    func body(content: Content) -> some View {
        content
            .overlay(alignment: .bottom) {
                if isPresented {
                    Color.black.opacity(0.15)
                        .ignoresSafeArea()
                        .onTapGesture(perform: onClose)
                        .transition(.opacity)
                        .accessibilityHidden(true)
                }
            }
            .overlay(alignment: .bottom) {
                if isPresented {
                    WhatsNewGuideCard(onClose: onClose)
                        .padding(.top, Self.topGap)
                        // the floating sheet already clears the home indicator,
                        // as the sheet's own content does (`fittedSheetDetent`)
                        .ignoresSafeArea(.container, edges: Self.bottomEdge)
                        .transition(reduceMotion ? .opacity : .move(edge: .bottom))
                }
            }
            // a pull down closes the card, not What's New
            .interactiveDismissDisabled(isPresented)
    }
}

/// `AddWidgetGuide` on a card with its own grabber. When it fits, a pull
/// down anywhere on it follows the finger; when it outgrows its room (small
/// phones, large text) it scrolls, and pulling past its top closes it, so
/// scrolling never drags the card.
private struct WhatsNewGuideCard: View {
    let onClose: () -> Void

    @State private var drag: CGFloat = 0

    /// The floating sheet's top corners.
    private static let cornerRadius: CGFloat = 38
    /// How far a pull travels before it closes the card.
    private static let closeDistance: CGFloat = 160

    var body: some View {
        ViewThatFits(in: .vertical) {
            card { guide }
                .offset(y: drag)
                .gesture(pullDown)
            card {
                ScrollView { guide }
                    .scrollBounceBehavior(.basedOnSize)
                    .onScrollGeometryChange(for: CGFloat.self) { $0.contentOffset.y + $0.contentInsets.top } action: {
                        if $1 < -Self.closeDistance / 2 {
                            onClose()
                        }
                    }
            }
        }
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, onClose)
    }

    private var guide: some View {
        AddWidgetGuide(onClose: onClose)
    }

    private func card(@ViewBuilder _ content: () -> some View) -> some View {
        content()
            .overlay(alignment: .top) {
                SheetGrabber()
                    .padding(.top, 5)
                    .accessibilityHidden(true)
            }
            .background {
                UnevenRoundedRectangle(
                    topLeadingRadius: Self.cornerRadius, topTrailingRadius: Self.cornerRadius, style: .continuous
                )
                .fill(Color(.systemGroupedBackground))
                .ignoresSafeArea(edges: .bottom)
            }
    }

    /// Follows the finger down (barely up), closes past `closeDistance` or on
    /// a flick, else springs back.
    private var pullDown: some Gesture {
        DragGesture()
            .onChanged { value in
                let pull = value.translation.height
                drag = pull > 0 ? pull : pull * 0.1
            }
            .onEnded { value in
                let flick = value.predictedEndTranslation.height - value.translation.height > 200
                if value.translation.height > Self.closeDistance || flick {
                    onClose()
                } else {
                    withAnimation(DS.Motion.snappy) { drag = 0 }
                }
            }
    }
}
