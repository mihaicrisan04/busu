import SwiftUI
import UIKit

/// Whether a finger is on the presented sheet, wherever it landed: the
/// graphic, a sideways swipe, the tabs, the grabber, a drag that pulls the
/// sheet down. A drag that closes the sheet never reports the lift; one that
/// springs it back does, once it's back. Never takes a touch from anyone.
struct SheetTouches: UIViewRepresentable {
    let onChange: (Bool) -> Void

    func makeUIView(context _: Context) -> Anchor {
        Anchor(onChange: onChange)
    }

    func updateUIView(_ anchor: Anchor, context _: Context) {
        anchor.onChange = onChange
    }

    static func dismantleUIView(_ anchor: Anchor, coordinator _: ()) {
        anchor.detach()
    }

    /// Sits in the sheet's background and hangs the recognizer on the
    /// presented view, which covers the whole sheet.
    final class Anchor: UIView, UIGestureRecognizerDelegate {
        var onChange: (Bool) -> Void
        private weak var sheet: UIViewController?
        private lazy var press: UILongPressGestureRecognizer = {
            let press = UILongPressGestureRecognizer(target: self, action: #selector(pressed))
            press.minimumPressDuration = 0
            press.allowableMovement = .greatestFiniteMagnitude
            press.cancelsTouchesInView = false
            press.delaysTouchesEnded = false
            press.delegate = self
            return press
        }()

        init(onChange: @escaping (Bool) -> Void) {
            self.onChange = onChange
            super.init(frame: .zero)
            isUserInteractionEnabled = false
        }

        @available(*, unavailable)
        required init?(coder _: NSCoder) {
            fatalError()
        }

        override func didMoveToWindow() {
            super.didMoveToWindow()
            detach()
            guard window != nil else { return }
            let owner = sequence(first: self as UIResponder, next: \.next).first { $0 is UIViewController }
            guard let presentation = (owner as? UIViewController)?.presentationController else { return }
            sheet = presentation.presentedViewController
            presentation.presentedView?.addGestureRecognizer(press)
        }

        func detach() {
            press.view?.removeGestureRecognizer(press)
        }

        @objc private func pressed(_ press: UILongPressGestureRecognizer) {
            switch press.state {
            case .began: onChange(true)
            case .ended, .cancelled, .failed: lifted()
            default: break
            }
        }

        private func lifted() {
            guard let closing = sheet?.transitionCoordinator else {
                onChange(false)
                return
            }
            closing.animate(alongsideTransition: nil) { [weak self] context in
                if context.isCancelled {
                    self?.onChange(false)
                }
            }
        }

        func gestureRecognizer(
            _: UIGestureRecognizer, shouldRecognizeSimultaneouslyWith _: UIGestureRecognizer
        ) -> Bool {
            true
        }
    }
}
