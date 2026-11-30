import SwiftUI
import UIKit

/// The whole day under the timetable's drums: a tick per departure of the
/// selected direction, a thumb on the selected drum's resting departure, hour
/// labels, and a Now chip once the drums leave now. A sideways drag scrubs both
/// drums, a tap jumps them; a vertical drag that starts here still scrolls the
/// sheet. Scrubbing only redraws the thumb: the ticks are one `Canvas` that
/// changes with the day, direction, schedule or minute.
struct HourRail: View {
    let range: RailRange
    /// Departure minutes of the selected direction on the selected day.
    let ticks: [Int]
    /// Changes with the day or direction: the ticks crossfade.
    let ticksKey: String
    /// Now, on today: earlier ticks are greyed.
    let dimBefore: Int?
    /// The selected drum's resting departure; nil (the dash) hides the thumb.
    let thumb: Int?
    let now: Int
    let showsNow: Bool
    let color: Color
    /// The finger's minute, each time it changes.
    let onScrub: (Int) -> Void
    let onScrubEnd: (Int) -> Void
    let onTap: (Int) -> Void
    let onNow: () -> Void
    /// VoiceOver adjust: +1 or -1 hour.
    let onStep: (Int) -> Void

    @State private var scrubX: CGFloat?
    @State private var scrubMinute: Int?
    @State private var haptic = 0
    @State private var chipWidth: CGFloat = 0
    @ScaledMetric(relativeTo: .caption2) private var labelRowHeight: CGFloat = 16
    @ScaledMetric(relativeTo: .caption2) private var labelWidth: CGFloat = 15
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private static let band: CGFloat = 20
    private static let labelTop: CGFloat = 28
    private static let thumbRadius: CGFloat = 3
    private static let thumbRing: CGFloat = 2

    private var showsChip: Bool {
        showsNow && range.minutes.contains(now)
    }

    var body: some View {
        GeometryReader { geo in
            let width = geo.size.width
            ZStack(alignment: .topLeading) {
                ZStack {
                    TickCanvas(range: range, ticks: ticks, dimBefore: dimBefore, color: color)
                        .equatable()
                        .id(ticksKey)
                        .transition(.opacity)
                }
                .frame(width: width, height: Self.band)
                .animation(reduceMotion ? nil : DrumMotion.ticks, value: ticksKey)
                labels(width: width)
                thumbMark(width: width)
                touchArea(width: width)
                ZStack {
                    if showsChip {
                        nowChip(width: width)
                            .transition(.opacity)
                    }
                }
                .animation(DrumMotion.ticks, value: showsChip)
            }
        }
        .frame(height: Self.labelTop + labelRowHeight)
        .sensoryFeedback(.selection, trigger: haptic)
    }

    // MARK: - Pieces

    /// Every 3 h, or every 6 h once the text is too large for 3; hidden under the chip.
    private func labels(width: CGFloat) -> some View {
        let hours = max(range.endHour - range.startHour, 1)
        let stride = width / CGFloat(hours) * 3 >= labelWidth + DS.Space.s ? 3 : 6
        let chipX = chipCenter(width: width)
        return ForEach(range.labelHours(every: stride), id: \.self) { hour in
            let center = range.x(for: hour * 60, width: width)
            Text(String(format: "%02d", hour % 24))
                .font(.caption2.weight(.semibold))
                .monospacedDigit()
                .foregroundStyle(.secondary)
                .fixedSize()
                .position(x: center, y: Self.labelTop + labelRowHeight / 2)
                .opacity(showsChip && abs(center - chipX) < (chipWidth + labelWidth) / 2 + DS.Space.xs ? 0 : 1)
                .animation(DrumMotion.ticks, value: showsChip)
        }
        .accessibilityHidden(true)
    }

    /// Grows under the finger; springs to the resting departure on release.
    @ViewBuilder
    private func thumbMark(width: CGFloat) -> some View {
        if let thumbX = scrubX ?? thumb.map({ range.x(for: $0, width: width) }) {
            let pressed = scrubX != nil
            RoundedRectangle(cornerRadius: Self.thumbRadius)
                .fill(color)
                .frame(width: pressed ? 7 : 5, height: pressed ? 36 : 30)
                .padding(Self.thumbRing)
                // a ring of page background, concentric with the thumb, cuts it out of the ticks
                .background(
                    RoundedRectangle(cornerRadius: Self.thumbRadius + Self.thumbRing)
                        .fill(Color(.systemGroupedBackground))
                )
                .animation(reduceMotion ? nil : DS.Motion.snappy, value: pressed)
                .position(x: thumbX, y: Self.band / 2)
                .animation(scrubX == nil && !reduceMotion ? DrumMotion.spin : nil, value: thumb)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }

    private func touchArea(width: CGFloat) -> some View {
        Color.clear
            .frame(width: width, height: Self.labelTop + labelRowHeight)
            .contentShape(.rect)
            .gesture(RailPan(
                onChange: { scrub(to: $0, width: width) },
                onEnd: endScrub
            ))
            .gesture(SpatialTapGesture().onEnded { tap(at: $0.location.x, width: width) })
            .accessibilityElement()
            .accessibilityLabel(Text("Jump to an hour"))
            .accessibilityValue(Text(verbatim: thumb.map(Departure.clock) ?? ""))
            .accessibilityAdjustableAction { direction in
                switch direction {
                case .increment: onStep(1)
                case .decrement: onStep(-1)
                @unknown default: break
                }
            }
    }

    private func nowChip(width: CGFloat) -> some View {
        Button(action: onNow) {
            HStack(spacing: DS.Space.xs) {
                Circle().frame(width: 5, height: 5)
                Text("Now")
            }
            .font(.caption.weight(.bold))
            .foregroundStyle(color)
            .padding(.horizontal, DS.Space.s)
            .frame(minHeight: 20)
            .background(Capsule().fill(color.opacity(0.14)))
            // a taller hit area than the 20 pt capsule
            .padding(.vertical, DS.Space.m)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .fixedSize()
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { chipWidth = $0 }
        .position(x: chipCenter(width: width), y: Self.labelTop + labelRowHeight / 2)
    }

    /// Now's x, kept clear of the rail's ends.
    private func chipCenter(width: CGFloat) -> CGFloat {
        let half = chipWidth / 2
        return min(max(range.x(for: now, width: width), half), max(width - half, half))
    }

    // MARK: - Gestures

    private func scrub(to location: CGFloat, width: CGFloat) {
        let clamped = min(max(location, 0), width)
        scrubX = clamped
        let minute = range.minute(at: clamped, width: width)
        guard minute != scrubMinute else { return }
        if let last = scrubMinute, TimetableAnchor.hourCrossings(from: last, to: minute) > 0 {
            haptic += 1
        }
        scrubMinute = minute
        onScrub(minute)
    }

    private func endScrub() {
        guard let minute = scrubMinute else { return }
        withAnimation(reduceMotion ? nil : DS.Motion.snappy) { scrubX = nil }
        scrubMinute = nil
        onScrubEnd(minute)
    }

    private func tap(at location: CGFloat, width: CGFloat) {
        haptic += 1
        onTap(range.minute(at: min(max(location, 0), width), width: width))
    }
}

/// One stroke per departure, all in one pass: greyed before now on today,
/// the line colour after.
private struct TickCanvas: View, Equatable {
    let range: RailRange
    let ticks: [Int]
    let dimBefore: Int?
    let color: Color

    var body: some View {
        Canvas { context, size in
            var past = Path()
            var upcoming = Path()
            for minute in ticks {
                let tickX = range.x(for: minute, width: size.width)
                let top = CGPoint(x: tickX, y: 2)
                let bottom = CGPoint(x: tickX, y: size.height - 2)
                if let dimBefore, minute < dimBefore {
                    past.move(to: top)
                    past.addLine(to: bottom)
                } else {
                    upcoming.move(to: top)
                    upcoming.addLine(to: bottom)
                }
            }
            let stroke = StrokeStyle(lineWidth: 1.2, lineCap: .round)
            context.stroke(past, with: .style(.quaternary), style: stroke)
            context.stroke(upcoming, with: .color(color.opacity(0.65)), style: stroke)
        }
        .accessibilityHidden(true)
    }
}

/// A pan that only starts when the finger moves more sideways than up or
/// down, and that the sheet's own pans wait on, so a vertical drag from the
/// rail scrolls the page or moves the detent instead of scrubbing.
private struct RailPan: UIGestureRecognizerRepresentable {
    let onChange: (CGFloat) -> Void
    let onEnd: () -> Void

    func makeCoordinator(converter _: CoordinateSpaceConverter) -> Coordinator {
        Coordinator()
    }

    func makeUIGestureRecognizer(context: Context) -> UIPanGestureRecognizer {
        let pan = UIPanGestureRecognizer()
        pan.delegate = context.coordinator
        return pan
    }

    func handleUIGestureRecognizerAction(_ pan: UIPanGestureRecognizer, context: Context) {
        switch pan.state {
        case .began, .changed:
            onChange(context.converter.localLocation.x)
        case .ended, .cancelled, .failed:
            onEnd()
        default:
            break
        }
    }

    final class Coordinator: NSObject, UIGestureRecognizerDelegate {
        func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
            guard let pan = recognizer as? UIPanGestureRecognizer else { return true }
            let velocity = pan.velocity(in: pan.view)
            return abs(velocity.x) > abs(velocity.y)
        }

        func gestureRecognizer(
            _: UIGestureRecognizer,
            shouldBeRequiredToFailBy other: UIGestureRecognizer
        ) -> Bool {
            other is UIPanGestureRecognizer
        }
    }
}
