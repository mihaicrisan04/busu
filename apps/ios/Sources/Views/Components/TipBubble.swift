import SwiftUI
import TipKit

/// What a tip says. No close button anywhere: a tap on the tip sends it away.
struct TipText: View {
    let title: Text?
    let message: Text?

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            title?
                .font(.subheadline.weight(.bold))
                .foregroundStyle(.primary)
            message?
                .font(.subheadline)
                .foregroundStyle(.secondary)
        }
        // the bubbles on the map are hosted outside the app's view tree
        .fontDesign(.rounded)
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, DS.Space.l)
        .padding(.vertical, DS.Space.m)
    }
}

private extension View {
    func closes(_ tip: any Tip) -> some View {
        onTapGesture { tip.invalidate(reason: .tipClosed) }
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isButton)
    }
}

/// TipKit's own popover, without the close button.
struct PlainTipStyle: TipViewStyle {
    func makeBody(configuration: Configuration) -> some View {
        TipText(title: configuration.title, message: configuration.message)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .closes(configuration.tip)
    }
}

/// Shows a tip we draw ourselves while its rules hold and it has the turn
/// (`AppTips.claimBubble`). Up long enough to be read, it had its one showing.
private struct TipTurn<T: Tip, Content: View>: View {
    let tip: T
    var onShownChange: (Bool) -> Void = { _ in }
    @ViewBuilder let content: (_ isShown: Bool) -> Content

    @State private var shownAt: Date?

    var body: some View {
        // the stack keeps the task alive while the content is empty
        ZStack { content(shownAt != nil) }
            .task {
                for await mayShow in tip.shouldDisplayUpdates {
                    guard !Task.isCancelled else { break }
                    if !mayShow {
                        goDown()
                    } else if shownAt == nil, AppTips.claimBubble() {
                        onShownChange(true)
                        withAnimation(DS.Motion.snappy) { shownAt = .now }
                    }
                }
            }
            .onDisappear { goDown() }
    }

    private func goDown() {
        guard let shownAt else { return }
        if Date.now.timeIntervalSince(shownAt) >= AppTips.readTime {
            tip.invalidate(reason: .tipClosed)
        }
        AppTips.bubbleWentDown()
        onShownChange(false)
        withAnimation(DS.Motion.snappy) { self.shownAt = nil }
    }
}

/// A tip that sits in the layout, in glass like the ones that float.
struct InlineTip<T: Tip>: View {
    let tip: T

    var body: some View {
        TipTurn(tip: tip) { isShown in
            if isShown {
                TipText(title: tip.title, message: tip.message)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .modifier(TipGlass(shape: RoundedRectangle(cornerRadius: TipBubbleShape.cornerRadius, style: .continuous)))
                    .closes(tip)
                    .transition(.opacity)
            }
        }
    }
}

/// The side of a bubble its tail is on, pointing at what the tip is about.
enum TipTail {
    case top, bottom, trailing

    fileprivate var edge: Edge.Set {
        switch self {
        case .top: .top
        case .bottom: .bottom
        case .trailing: .trailing
        }
    }

    fileprivate var anchor: UnitPoint {
        switch self {
        case .top: .top
        case .bottom: .bottom
        case .trailing: .trailing
        }
    }
}

/// A tip placed by us, where TipKit's popover can't point (a bus on the map) or
/// picks its own side (a button in a row): a glass bubble with a tail.
struct AnchoredTipBubble<T: Tip>: View {
    let tip: T
    var tail: TipTail = .bottom
    /// Fixed, for a bubble that must not cover what's beside it.
    var width: CGFloat?
    /// Undoes the scale of what it rides on, so the type stays its size.
    var scale: CGFloat = 1
    var onShownChange: (Bool) -> Void = { _ in }

    private var text: some View {
        TipText(title: tip.title, message: tip.message)
            .frame(width: width, alignment: .leading)
            .frame(maxWidth: width == nil ? TipBubbleShape.maxWidth : nil)
            .padding(tail.edge, TipBubbleShape.tailLength)
    }

    var body: some View {
        TipTurn(tip: tip, onShownChange: onShownChange) { isShown in
            // the hidden copy holds the bubble's room, so it closes where it stands
            ZStack {
                text.hidden()
                if isShown {
                    text
                        .modifier(TipGlass(shape: TipBubbleShape(tail: tail)))
                        .closes(tip)
                        .transition(.scale(scale: 0.9, anchor: tail.anchor).combined(with: .opacity))
                }
            }
            .scaleEffect(scale, anchor: tail.anchor)
        }
    }
}

/// Liquid Glass where the system has it, the material TipKit falls back to elsewhere.
private struct TipGlass<S: Shape>: ViewModifier {
    let shape: S

    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content.glassEffect(.regular, in: shape)
        } else {
            content
                .background(.regularMaterial, in: shape)
                .shadow(color: .black.opacity(0.18), radius: 8, y: 4)
        }
    }
}

/// A rounded bubble and its tail, as one piece.
private struct TipBubbleShape: Shape {
    let tail: TipTail

    static let cornerRadius: CGFloat = 18
    static let tailLength: CGFloat = 9
    static let maxWidth: CGFloat = 260

    func path(in rect: CGRect) -> Path {
        switch tail {
        case .bottom:
            Self.tailDown(in: rect)
        case .top:
            Self.tailDown(in: rect)
                .applying(CGAffineTransform(a: 1, b: 0, c: 0, d: -1, tx: 0, ty: rect.minY + rect.maxY))
        case .trailing:
            // the same bubble, mirrored over its diagonal
            Self.tailDown(in: CGRect(x: rect.minY, y: rect.minX, width: rect.height, height: rect.width))
                .applying(CGAffineTransform(a: 0, b: 1, c: 1, d: 0, tx: 0, ty: 0))
        }
    }

    private static func tailDown(in rect: CGRect) -> Path {
        let body = CGRect(x: rect.minX, y: rect.minY, width: rect.width, height: rect.height - tailLength)
        var tail = Path()
        tail.move(to: CGPoint(x: rect.midX - 11, y: body.maxY))
        tail.addLine(to: CGPoint(x: rect.midX + 11, y: body.maxY))
        tail.addLine(to: CGPoint(x: rect.midX + 2.5, y: rect.maxY - 2))
        tail.addQuadCurve(
            to: CGPoint(x: rect.midX - 2.5, y: rect.maxY - 2),
            control: CGPoint(x: rect.midX, y: rect.maxY + 1)
        )
        tail.closeSubpath()
        return Path(roundedRect: body, cornerRadius: cornerRadius, style: .continuous).union(tail)
    }
}
