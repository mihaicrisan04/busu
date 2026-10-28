import SwiftUI

/// The Friday announcement in the map's status slot: rides are free today.
/// Tapping it, swiping it up or waiting five seconds dismisses it; the timer
/// holds while a finger is on it.
struct VinereaVerdePill: View {
    static let lifetime: Duration = .seconds(5)

    let onDismiss: () -> Void

    @State private var remaining = lifetime
    @State private var isTouching = false
    @State private var dragOffset: CGFloat = 0

    var body: some View {
        VinereaVerdePillLabel()
            .offset(y: dragOffset)
            .gesture(drag)
            .accessibilityAddTraits(.isButton)
            .accessibilityAction { onDismiss() }
            .task(id: isTouching) { await countDown() }
            .onAppear {
                AccessibilityNotification.Announcement(
                    "\(String(localized: "Vinerea Verde")). \(String(localized: "Public transport is free today"))"
                ).post()
            }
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

/// The pill itself: the same glass capsule as `LiveStatusPillLabel`, with a
/// close glyph. The whole pill is the tap target, so the glyph's column only
/// needs to read as one.
struct VinereaVerdePillLabel: View {
    var body: some View {
        HStack(spacing: DS.Space.s) {
            Image(systemName: "leaf.fill")
                .foregroundStyle(.green)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                Text("Vinerea Verde")
                    .font(.footnote.weight(.bold))
                Text("Public transport is free today")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            .lineLimit(1)
            // the Romanian detail is a near fit between the map controls on 390pt phones
            .minimumScaleFactor(0.9)
            Image(systemName: "xmark")
                .font(.caption2.weight(.bold))
                .foregroundStyle(.secondary)
                .frame(width: 32)
                .accessibilityLabel("Close")
        }
        .padding(.leading, DS.Space.card)
        .padding(.vertical, DS.Space.s)
        .contentShape(.capsule)
        .modifier(GlassCapsule())
        .accessibilityElement(children: .combine)
    }
}
