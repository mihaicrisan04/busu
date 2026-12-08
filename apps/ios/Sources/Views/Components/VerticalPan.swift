import SwiftUI

/// A pan that only starts up or down, so a sideways swipe starting on it
/// still moves a pager underneath. Reports in window coordinates; a cancelled
/// pan ends with no velocity.
struct VerticalPan: UIGestureRecognizerRepresentable {
    let onChange: (_ translation: CGFloat) -> Void
    let onEnd: (_ velocity: CGFloat?) -> Void

    func makeUIGestureRecognizer(context: Context) -> UIPanGestureRecognizer {
        let pan = UIPanGestureRecognizer()
        pan.delegate = context.coordinator
        return pan
    }

    func makeCoordinator(converter _: CoordinateSpaceConverter) -> Coordinator {
        Coordinator()
    }

    func handleUIGestureRecognizerAction(_ pan: UIPanGestureRecognizer, context _: Context) {
        switch pan.state {
        case .began, .changed: onChange(pan.translation(in: nil).y)
        case .ended: onEnd(pan.velocity(in: nil).y)
        case .cancelled, .failed: onEnd(nil)
        default: break
        }
    }

    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
            guard let pan = recognizer as? UIPanGestureRecognizer else { return true }
            let velocity = pan.velocity(in: nil)
            return abs(velocity.y) > abs(velocity.x)
        }
    }
}
