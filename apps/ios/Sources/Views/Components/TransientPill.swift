import SwiftUI

/// A pill in the map's status slot that leaves on its own: tapping it,
/// swiping it up or waiting out `lifetime` dismisses it. The timer holds while
/// a finger is on it. A button inside the label still gets its own taps.
struct TransientPill<Label: View>: View {
    let onDismiss: () -> Void
    let label: Label

    @State private var remaining: Duration
    @State private var isTouching = false
    @State private var dragOffset: CGFloat = 0

    init(lifetime: Duration, onDismiss: @escaping () -> Void, @ViewBuilder label: () -> Label) {
        self.onDismiss = onDismiss
        self.label = label()
        _remaining = State(initialValue: lifetime)
    }

    var body: some View {
        label
            .offset(y: dragOffset)
            .gesture(drag)
            .accessibilityAction(.escape, onDismiss)
            .task(id: isTouching) { await countDown() }
    }

    /// Follows the finger upward (resisting downward); a tap or an upward
    /// flick dismisses, anything else springs back and resumes the timer.
    private var drag: some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                isTouching = true
                let dy = value.translation.height
                dragOffset = dy < 0 ? dy : dy / 4
            }
            .onEnded { value in
                let moved = abs(value.translation.width) + abs(value.translation.height)
                if moved < 8 || value.translation.height < -20 || value.predictedEndTranslation.height < -50 {
                    onDismiss()
                } else {
                    withAnimation(DS.Motion.snappy) { dragOffset = 0 }
                    isTouching = false
                }
            }
    }

    private func countDown() async {
        guard !isTouching else { return }
        let start = ContinuousClock.now
        do {
            try await Task.sleep(for: remaining)
            onDismiss()
        } catch {
            remaining -= ContinuousClock.now - start
        }
    }
}
