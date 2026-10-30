import SwiftUI

/// The default hero: a big stamp in the empty states' style that carries the
/// version as live text, so a release needs no new art. Geometry is laid out on
/// the same 1024-unit canvas as the signage SVGs.
struct StampHero: View {
    let stamp: WhatsNewStamp
    let label: String?
    let size: CGFloat
    let tone: StampTone

    var body: some View {
        Stamp(tone: tone) {
            glyph.frame(width: size, height: size)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }

    @ViewBuilder
    private var glyph: some View {
        switch stamp {
        case .bus: bus
        case .postage: postage
        case .seal: seal
        case .ticket: ticket
        }
    }

    /// One unit of the 1024 canvas, in points.
    private var unit: CGFloat {
        size / 1024
    }

    // MARK: - Stamps

    /// The signage bus with the version on its windscreen.
    private var bus: some View {
        ZStack {
            Image("whatsnew-bus")
                .renderingMode(.template)
                .resizable()
                .scaledToFit()
            badge(fontSize: 250, width: 520)
                .offset(y: -27 * unit)
        }
    }

    /// A perforated postage stamp: a small bus over a big version.
    private var postage: some View {
        ZStack {
            PostageShape().fill(style: FillStyle(eoFill: true))
            Image("whatsnew-bus")
                .renderingMode(.template)
                .resizable()
                .scaledToFit()
                .frame(width: label == nil ? 480 * unit : 360 * unit)
                .offset(y: label == nil ? 0 : -130 * unit)
            if label != nil {
                badge(fontSize: 300, width: 500)
                    .offset(y: 175 * unit)
            }
        }
    }

    /// A round rubber stamp, set a little crooked, the words running around the ring.
    private var seal: some View {
        ZStack {
            Circle()
                .strokeBorder(lineWidth: 50 * unit)
                .frame(width: 900 * unit, height: 900 * unit)
            Circle()
                .strokeBorder(lineWidth: 22 * unit)
                .frame(width: 500 * unit, height: 500 * unit)
            RingText(text: ringText, radius: 318 * unit, fontSize: 74 * unit)
            badge(fontSize: 230, width: 400)
        }
        .rotationEffect(.degrees(-10))
    }

    /// A bus ticket with the version punched out of it.
    private var ticket: some View {
        ZStack {
            TicketShape().fill(style: FillStyle(eoFill: true))
            badge(fontSize: 250, width: 480)
                .offset(x: -115 * unit)
                .blendMode(.destinationOut)
            Image(systemName: "sparkle")
                .font(.system(size: 110 * unit, weight: .bold))
                .offset(x: 297 * unit)
                .blendMode(.destinationOut)
        }
        .compositingGroup()
        .rotationEffect(.degrees(-6))
    }

    // MARK: - Parts

    /// The version, or a sparkle when the tuning hides it.
    @ViewBuilder
    private func badge(fontSize: CGFloat, width: CGFloat) -> some View {
        if let label {
            Text(verbatim: label)
                .font(.system(size: fontSize * unit, weight: .black, design: .rounded))
                .lineLimit(1)
                .minimumScaleFactor(0.4)
                .frame(width: width * unit)
        } else {
            Image(systemName: "sparkles")
                .font(.system(size: fontSize * 0.75 * unit, weight: .bold))
        }
    }

    private var ringText: String {
        "\(String(localized: "What’s new")) · Busu Cluj · ".uppercased()
    }
}

/// Characters spaced evenly around a circle, reading clockwise from the top.
private struct RingText: View {
    let text: String
    let radius: CGFloat
    let fontSize: CGFloat

    var body: some View {
        let characters = Array(text)
        ZStack {
            ForEach(characters.indices, id: \.self) { index in
                Text(verbatim: String(characters[index]))
                    .font(.system(size: fontSize, weight: .heavy, design: .rounded))
                    .offset(y: -radius)
                    .rotationEffect(.degrees(Double(index) / Double(characters.count) * 360))
            }
        }
    }
}

/// The postage stamp's perforated edge around an open window.
private struct PostageShape: Shape {
    func path(in rect: CGRect) -> Path {
        let unit = rect.width / 1024
        let outer = CGRect(x: 170, y: 90, width: 684, height: 844).scaled(by: unit)
        var holes = Path()
        for center in perforations(around: outer, step: 76 * unit) {
            holes.addEllipse(in: CGRect(x: center.x - 26 * unit, y: center.y - 26 * unit, width: 52 * unit, height: 52 * unit))
        }
        return Path(outer)
            .subtracting(holes)
            .subtracting(Path(CGRect(x: 236, y: 156, width: 552, height: 712).scaled(by: unit)))
    }

    private func perforations(around rect: CGRect, step: CGFloat) -> [CGPoint] {
        func along(_ length: CGFloat) -> [CGFloat] {
            let count = Int(length / step)
            let inset = (length - CGFloat(count - 1) * step) / 2
            return (0 ..< count).map { inset + CGFloat($0) * step }
        }
        let horizontal = along(rect.width).flatMap { x in
            [CGPoint(x: rect.minX + x, y: rect.minY), CGPoint(x: rect.minX + x, y: rect.maxY)]
        }
        let vertical = along(rect.height).flatMap { y in
            [CGPoint(x: rect.minX, y: rect.minY + y), CGPoint(x: rect.maxX, y: rect.minY + y)]
        }
        return horizontal + vertical
    }
}

/// A ticket: rounded card, a notch on each side and a perforated stub.
private struct TicketShape: Shape {
    func path(in rect: CGRect) -> Path {
        let unit = rect.width / 1024
        let card = Path(roundedRect: CGRect(x: 112, y: 272, width: 800, height: 480).scaled(by: unit), cornerRadius: 40 * unit)
        var cuts = Path()
        for x in [112.0, 912.0] {
            cuts.addEllipse(in: CGRect(x: x - 50, y: 462, width: 100, height: 100).scaled(by: unit))
        }
        for y in stride(from: 318.0, through: 714, by: 44) {
            cuts.addEllipse(in: CGRect(x: 671, y: y - 11, width: 22, height: 22).scaled(by: unit))
        }
        return card.subtracting(cuts)
    }
}

private extension CGRect {
    func scaled(by factor: CGFloat) -> CGRect {
        CGRect(x: minX * factor, y: minY * factor, width: width * factor, height: height * factor)
    }
}

#Preview("Stamps") {
    VStack(spacing: DS.Space.xl) {
        ForEach(WhatsNewStamp.allCases, id: \.self) { stamp in
            HStack(spacing: DS.Space.xl) {
                StampHero(stamp: stamp, label: "1.2", size: 120, tone: .purple)
                StampHero(stamp: stamp, label: "2", size: 120, tone: .neutral)
            }
        }
    }
    .frame(maxWidth: .infinity, maxHeight: .infinity)
    .background(Color(.systemGroupedBackground))
}
