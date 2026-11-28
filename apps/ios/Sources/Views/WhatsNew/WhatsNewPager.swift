import SwiftUI
import UIKit

/// The part of the sheet that changes per item: the graphic, then the chip and
/// the description in a block as tall as the tallest item's. Swiping
/// sideways follows the finger and commits past a third of the width or on a
/// flick; the outgoing page slides 40 pt and fades, the incoming one comes in
/// from the other side. Vertical drags are left to the sheet.
struct WhatsNewPager: View {
    let pages: [WhatsNewPage]
    let selection: Int
    let beats: Set<Int>
    let graphicHeight: CGFloat
    let onSelect: (Int) -> Void
    /// A finger went down on the graphic (true) or lifted (false).
    let onTouch: (Bool) -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drag: CGFloat = 0
    @State private var width: CGFloat = 0
    /// How far the page that just left had been dragged, so it carries on
    /// from there instead of springing back first.
    @State private var exit = Exit()

    private static let slide: CGFloat = 40

    var body: some View {
        VStack(spacing: 20) {
            ZStack {
                ForEach(pages.indices, id: \.self) { index in
                    WhatsNewGraphic(kind: pages[index].graphic, icon: pages[index].icon, beat: beats.contains(index))
                        .modifier(PageMotion(index: index, selection: selection, offset: offset(index)))
                }
            }
            .frame(height: graphicHeight)
            // nothing around it may set `accessibilityHidden(false)`: the
            // outermost one wins and would bring the graphics back
            .accessibilityHidden(true)
            // top-aligned so every item's chip sits the same gap under the graphic
            ZStack(alignment: .top) {
                ForEach(pages.indices, id: \.self) { index in
                    WhatsNewItemText(page: pages[index])
                        .hidden()
                        .accessibilityHidden(true)
                }
                ForEach(pages.indices, id: \.self) { index in
                    WhatsNewItemText(page: pages[index])
                        .modifier(PageMotion(index: index, selection: selection, offset: offset(index)))
                        .accessibilityHidden(index != selection)
                }
            }
        }
        .overlay {
            PagerGestures(pressArea: graphicHeight, onTouch: onTouch, onDrag: dragged, onRelease: released)
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .accessibilityScrollAction { edge in
            switch edge {
            case .trailing: onSelect(min(selection + 1, pages.count - 1))
            case .leading: onSelect(max(selection - 1, 0))
            default: break
            }
        }
    }

    private func offset(_ index: Int) -> CGFloat {
        guard !reduceMotion else { return 0 }
        if index == selection {
            return drag
        }
        return index < selection ? -(Self.slide + exit.leading) : Self.slide + exit.trailing
    }

    private func dragged(_ translation: CGFloat) {
        if drag == 0 {
            exit = Exit()
        }
        let pastEnd = (selection == 0 && translation > 0) || (selection == pages.count - 1 && translation < 0)
        drag = pastEnd ? translation * 0.3 : translation
    }

    private func released(_ translation: CGFloat, _ velocity: CGFloat) {
        let flick = abs(velocity) > 500 && velocity.sign == translation.sign
        let target = translation < 0 ? selection + 1 : selection - 1
        guard translation != 0, abs(translation) > width / 3 || flick, pages.indices.contains(target) else {
            withAnimation(DS.Motion.snappy) { drag = 0 }
            return
        }
        withAnimation(DS.Motion.snappy) {
            exit = target > selection ? Exit(leading: abs(drag)) : Exit(trailing: abs(drag))
            drag = 0
        }
        onSelect(target)
    }

    private struct Exit: Equatable {
        var leading: CGFloat = 0
        var trailing: CGFloat = 0
    }
}

/// Only the current page shows and takes touches.
private struct PageMotion: ViewModifier {
    let index: Int
    let selection: Int
    let offset: CGFloat

    func body(content: Content) -> some View {
        let isCurrent = index == selection
        content
            .offset(x: offset)
            .opacity(isCurrent ? 1 : 0)
            .zIndex(isCurrent ? 1 : 0)
            .allowsHitTesting(isCurrent)
    }
}

/// An item's chip, while the gift runs, over its description: the title as
/// a bold lead, then the body.
struct WhatsNewItemText: View {
    let page: WhatsNewPage

    var body: some View {
        VStack(spacing: 10) {
            if let chip = page.chip {
                WhatsNewChipBadge(chip: chip)
            }
            Text(description)
                .font(.body)
                .lineSpacing(3)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 10)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .combine)
    }

    private var description: AttributedString {
        var lead = AttributedString(page.lead)
        lead.font = .body.bold()
        lead.foregroundColor = .primary
        return lead + AttributedString(" " + page.body)
    }
}

/// "Free until 8 March", with the gift's real end in the reader's language.
struct WhatsNewChipBadge: View {
    let chip: WhatsNewChip

    var body: some View {
        switch chip {
        case .gift: PlusGiftChip(until: Plus.giftEndsAt)
        case .inPlus: PlusGiftChip(Text("In Busu+, free until \(Plus.day(Plus.giftEndsAt))"))
        }
    }
}

// MARK: - Gestures

/// The page area's touches, on a plain UIKit view over it (nothing under it
/// takes taps): a pan that only starts sideways, so a downward drag still
/// pulls the sheet, and a finger resting on the graphic, alongside both.
private struct PagerGestures: UIViewRepresentable {
    /// How far down from the top a resting finger counts: the graphic.
    let pressArea: CGFloat
    let onTouch: (Bool) -> Void
    let onDrag: (CGFloat) -> Void
    let onRelease: (_ translation: CGFloat, _ velocity: CGFloat) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIView(context: Context) -> UIView {
        let view = UIView()
        let pan = UIPanGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.panned))
        pan.delegate = context.coordinator
        view.addGestureRecognizer(pan)
        let press = UILongPressGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.pressed))
        press.minimumPressDuration = 0
        press.allowableMovement = .greatestFiniteMagnitude
        press.cancelsTouchesInView = false
        press.delegate = context.coordinator
        view.addGestureRecognizer(press)
        return view
    }

    func updateUIView(_: UIView, context: Context) {
        context.coordinator.gestures = self
    }

    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        var gestures: PagerGestures
        private var isTouching = false

        init(_ gestures: PagerGestures) {
            self.gestures = gestures
        }

        @objc func panned(_ pan: UIPanGestureRecognizer) {
            let translation = pan.translation(in: pan.view).x
            switch pan.state {
            case .began, .changed: gestures.onDrag(translation)
            case .ended: gestures.onRelease(translation, pan.velocity(in: pan.view).x)
            case .cancelled, .failed: gestures.onRelease(0, 0)
            default: break
            }
        }

        @objc func pressed(_ press: UILongPressGestureRecognizer) {
            switch press.state {
            case .began:
                guard press.location(in: press.view).y <= gestures.pressArea else { return }
                isTouching = true
                gestures.onTouch(true)
            case .ended, .cancelled, .failed:
                guard isTouching else { return }
                isTouching = false
                gestures.onTouch(false)
            default: break
            }
        }

        func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
            guard let pan = recognizer as? UIPanGestureRecognizer else { return true }
            let velocity = pan.velocity(in: pan.view)
            return abs(velocity.x) > abs(velocity.y)
        }

        /// The resting finger never gets in anyone's way; the pan and the
        /// sheet's drag exclude each other, so one direction wins.
        func gestureRecognizer(
            _ recognizer: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith other: UIGestureRecognizer
        ) -> Bool {
            recognizer is UILongPressGestureRecognizer || other is UILongPressGestureRecognizer
        }
    }
}
