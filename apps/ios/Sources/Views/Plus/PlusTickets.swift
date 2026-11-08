import SwiftUI

/// How the yearly card lays out its tickets. Settings → Developer → Busu+
/// paywall switches it to compare.
enum PlusTicketLayout: String, CaseIterable {
    /// Side by side.
    case row
    /// Dropped on the table, each at a slight angle and overlapping the last.
    case stacked

    static let shipping = stacked
    static let storageKey = "debug.plus.ticketLayout"
}

/// "That's about one bus ticket a month": the whole tickets the month pays,
/// the next one coloured only as far as the money goes, then "≈ 1¼ bilete".
/// Plays once when it first appears.
struct PlusTicketRow: View {
    let count: TicketCount
    let layout: PlusTicketLayout

    @ScaledMetric(relativeTo: .callout) private var ticketWidth: CGFloat = 66
    @ScaledMetric(relativeTo: .subheadline) private var labelSize: CGFloat = 14
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var landed = 0
    @State private var isFilled = false
    @State private var showsLabel = false
    @State private var hasPlayed = false

    private enum Timing {
        static let landing = 0.24
        static let nextTicket = 0.12
        static let fillDelay = 0.34
        static let fill = 0.38
        static let label = 0.22
    }

    var body: some View {
        HStack(spacing: DS.Space.m) {
            tickets
            label
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spoken)
        .task { await play() }
    }

    // MARK: - Parts

    @ViewBuilder
    private var tickets: some View {
        switch layout {
        case .row:
            HStack(spacing: DS.Space.s) {
                ForEach(Array(count.shares.enumerated()), id: \.offset) { index, share in
                    ticket(index, share: share)
                }
            }
        case .stacked:
            ZStack(alignment: .topLeading) {
                ForEach(Array(count.shares.enumerated()), id: \.offset) { index, share in
                    ticket(index, share: share)
                        .rotationEffect(.degrees(Self.tilts[index % Self.tilts.count]))
                        .offset(x: 2 + CGFloat(index) * ticketWidth * Self.stackStep, y: stackInset)
                }
            }
            .frame(
                width: ticketWidth * (1 + CGFloat(count.shares.count - 1) * Self.stackStep) + 4,
                height: ticketWidth / BusTicket.aspectRatio + 2 * stackInset,
                alignment: .topLeading
            )
        }
    }

    private func ticket(_ index: Int, share: Double) -> some View {
        let isLanded = landed > index
        let landingOffset: CGFloat = layout == .stacked ? -6 : 4
        let landingScale: CGFloat = layout == .stacked ? 1.08 : 0.9
        let isPartial = share < 1
        return BusTicket(
            share: isPartial && !isFilled && !reduceMotion ? 0 : share,
            showsShare: !isPartial || isFilled || !reduceMotion
        )
        .frame(width: ticketWidth)
        .opacity(isLanded ? 1 : 0)
        .scaleEffect(isLanded || reduceMotion ? 1 : landingScale)
        .offset(y: isLanded || reduceMotion ? 0 : landingOffset)
    }

    private var label: some View {
        Text(count.isAboutOne ? "≈ \(count.glyphs) ticket" : "≈ \(count.glyphs) tickets")
            .font(.system(size: labelSize, weight: .heavy))
            .monospacedDigit()
            .foregroundStyle(.secondary)
            .lineLimit(1)
            .opacity(showsLabel ? 1 : 0)
            .offset(x: showsLabel || reduceMotion ? 0 : -3)
    }

    /// "About one and a quarter bus tickets a month"
    private var spoken: Text {
        let tickets = count.aboutWhole
        return switch (tickets, count.aboutFraction) {
        case (0, _): Text("Less than one bus ticket a month")
        case (_, .zero): Text("About \(tickets) bus tickets a month")
        case (_, .quarter): Text("About \(tickets) and a quarter bus tickets a month")
        case (_, .third): Text("About \(tickets) and a third bus tickets a month")
        case (_, .half): Text("About \(tickets) and a half bus tickets a month")
        case (_, .twoThirds): Text("About \(tickets) and two thirds bus tickets a month")
        case (_, .threeQuarters): Text("About \(tickets) and three quarters bus tickets a month")
        }
    }

    // MARK: - Stacked

    private static let tilts: [Double] = [-6, 4, -3, 5]
    /// Each ticket starts this far along the last one, in ticket widths.
    private static let stackStep: CGFloat = 0.68

    /// Room above and below for the tilted corners.
    private var stackInset: CGFloat {
        ticketWidth * 0.06 + 2
    }

    // MARK: - Entrance

    /// The tickets land one after the other, the last fills to the month's
    /// share, then the label fades in. Plain fades with Reduce Motion.
    private func play() async {
        guard !hasPlayed else { return }
        hasPlayed = true
        let ease = { (duration: Double) in Animation.timingCurve(0.2, 0.8, 0.2, 1, duration: duration) }
        let tickets = count.shares.count
        for index in 0 ..< tickets {
            withAnimation(ease(Timing.landing)) { landed = index + 1 }
            try? await Task.sleep(for: .seconds(Timing.nextTicket))
        }
        let fillStart = Timing.fillDelay + Double(max(tickets - 2, 0)) * Timing.nextTicket
        try? await Task.sleep(for: .seconds(fillStart - Double(tickets) * Timing.nextTicket))
        withAnimation(ease(Timing.fill)) { isFilled = true }
        try? await Task.sleep(for: .seconds(Timing.fill - 0.12))
        withAnimation(ease(Timing.label)) { showsLabel = true }
    }
}

/// A Cluj bus ticket, flat: paper with a torn left edge, the orange-red stripe
/// with its punch dots, print lines and the faint blocks on the right. The
/// part past `share` is greyed out, past a dashed perforation.
struct BusTicket: View {
    static let aspectRatio: CGFloat = TicketGeometry.size.width / TicketGeometry.size.height

    /// How much of the ticket is in colour, from its torn edge.
    var share: Double = 1
    /// False keeps the coloured part hidden: Reduce Motion fades it in instead of growing it.
    var showsShare = true

    var body: some View {
        ZStack(alignment: .leading) {
            if share < 1 || !showsShare {
                TicketLayers(palette: .unpaid)
            }
            TicketLayers(palette: .paid)
                .mask(alignment: .leading) {
                    GeometryReader { proxy in
                        Rectangle().frame(width: proxy.size.width * share)
                    }
                }
                .opacity(showsShare ? 1 : 0)
            if share < 1 {
                GeometryReader { proxy in
                    Perforation()
                        .stroke(PlusPalette.Ticket.unpaid.dots, style: StrokeStyle(lineWidth: 1.25, dash: [2, 1.5]))
                        .frame(width: 1.25)
                        .padding(.vertical, 1)
                        .offset(x: proxy.size.width * share)
                }
                .opacity(showsShare && share > 0 ? 1 : 0)
            }
        }
        .overlay {
            TicketShape().stroke(PlusPalette.Ticket.edge, lineWidth: 0.75)
        }
        .aspectRatio(Self.aspectRatio, contentMode: .fit)
        .compositingGroup()
        .shadow(color: PlusPalette.Ticket.shadow, radius: 1, y: 0.5)
        .accessibilityHidden(true)
    }
}

/// `ticket.svg`'s layout, in its 72 × 24 units.
private enum TicketGeometry {
    static let size = CGSize(width: 72, height: 24)
    static let stripe = CGRect(x: 7, y: 0, width: 5, height: 24)
    static let dots = [4, 9.33, 14.67, 20].map { CGPoint(x: stripe.midX, y: $0) }
    static let dotRadius: CGFloat = 0.85
    static let printLines = [CGRect(x: 17, y: 5.6, width: 30, height: 1.8),
                             CGRect(x: 17, y: 11.1, width: 22, height: 1.8),
                             CGRect(x: 17, y: 16.6, width: 27, height: 1.8)]
    static let blocks = [CGRect(x: 55, y: 4, width: 12, height: 6), CGRect(x: 55, y: 14, width: 12, height: 6)]
    static let blockRadius: CGFloat = 1.5
    static let cornerRadius: CGFloat = 2.5
    /// The torn edge zigzags between these two x positions every `tearStep` units.
    static let tearInner: CGFloat = 1.9
    static let tearOuter: CGFloat = 0.4
    static let tearStep: CGFloat = 1.5
}

/// The ticket's paper: rounded on the right, torn on the left.
private struct TicketShape: Shape {
    func path(in rect: CGRect) -> Path {
        let geometry = TicketGeometry.self
        let size = geometry.size
        let radius = geometry.cornerRadius
        var path = Path()
        path.move(to: CGPoint(x: geometry.tearInner, y: 0))
        path.addLine(to: CGPoint(x: size.width - radius, y: 0))
        path.addArc(
            tangent1End: CGPoint(x: size.width, y: 0),
            tangent2End: CGPoint(x: size.width, y: radius),
            radius: radius
        )
        path.addLine(to: CGPoint(x: size.width, y: size.height - radius))
        path.addArc(
            tangent1End: CGPoint(x: size.width, y: size.height),
            tangent2End: CGPoint(x: size.width - radius, y: size.height),
            radius: radius
        )
        path.addLine(to: CGPoint(x: geometry.tearInner, y: size.height))
        let teeth = stride(from: size.height - geometry.tearStep, to: 0, by: -geometry.tearStep)
        for (index, tooth) in teeth.enumerated() {
            path.addLine(to: CGPoint(x: index.isMultiple(of: 2) ? geometry.tearOuter : geometry.tearInner, y: tooth))
        }
        path.closeSubpath()
        return path.applying(CGAffineTransform(translationX: rect.minX, y: rect.minY)
            .scaledBy(x: rect.width / size.width, y: rect.height / size.height))
    }
}

/// One colouring of the whole ticket.
private struct TicketLayers: View {
    let palette: PlusPalette.Ticket

    var body: some View {
        Canvas { context, size in
            let geometry = TicketGeometry.self
            context.scaleBy(x: size.width / geometry.size.width, y: size.height / geometry.size.height)
            let paper = TicketShape().path(in: CGRect(origin: .zero, size: geometry.size))
            context.fill(paper, with: .color(palette.paper))
            context.fill(Path(geometry.stripe), with: .color(palette.stripe))
            let radius = geometry.dotRadius
            for dot in geometry.dots {
                let bounds = CGRect(x: dot.x - radius, y: dot.y - radius, width: 2 * radius, height: 2 * radius)
                context.fill(Path(ellipseIn: bounds), with: .color(palette.dots))
            }
            for line in geometry.printLines {
                context.fill(Path(roundedRect: line, cornerRadius: line.height / 2), with: .color(palette.print))
            }
            for block in geometry.blocks {
                let path = Path(roundedRect: block, cornerRadius: geometry.blockRadius)
                context.fill(path, with: .color(palette.pattern))
            }
        }
    }
}

/// The dashed line where the paid part of a ticket ends.
private struct Perforation: Shape {
    func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: CGPoint(x: rect.minX, y: rect.minY))
            path.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
        }
    }
}

#Preview {
    VStack(alignment: .leading, spacing: 24) {
        ForEach(PlusTicketLayout.allCases, id: \.self) { layout in
            PlusTicketRow(count: TicketCount(perMonth: Decimal(string: "4.17")!)!, layout: layout)
        }
    }
    .padding()
}
