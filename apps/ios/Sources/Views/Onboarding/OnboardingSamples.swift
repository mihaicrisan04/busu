import SwiftUI

/// Page 2's card: a station sheet at its first height, built from the real
/// station rows with sample buses at 9:41, no network. Line 30 rolls from 3
/// to 2 minutes once the rows are in.
struct OnboardingStationCard: View {
    let shown: Bool
    @State private var arrived = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @ScaledMetric(relativeTo: .title2) private var nameSize: CGFloat = 24

    private struct Bus {
        let line: String
        let headsign: String
        let minutes: Int
        /// The two after it, in minutes after 9:41.
        let later: [Double]
    }

    private static let buses = [
        Bus(line: "30", headsign: "Cart. Grigorescu", minutes: 2, later: [10, 18]),
        Bus(line: "35", headsign: "P-ța Gării", minutes: 6, later: [17, 28]),
        Bus(line: "24", headsign: "Bucium", minutes: 11, later: [26, 41]),
        Bus(line: "A1", headsign: "Aeroport", minutes: 14, later: [34, 54])
    ]

    var body: some View {
        VStack(spacing: 0) {
            SheetGrabber()
            HStack {
                Text(verbatim: "Sora")
                    .font(.system(size: nameSize, weight: .heavy))
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                    .layoutPriority(1)
                Spacer(minLength: DS.Space.s)
                FavoriteStarButton(isFavorite: false, color: .secondary) {}
            }
            .padding(.top, DS.Space.card)
            .padding(.bottom, DS.Space.s)
            Hairline()
            ForEach(Array(Self.buses.enumerated()), id: \.offset) { index, bus in
                StationLineRow(
                    line: WidgetSamples.stationLine(
                        bus.line, headsign: bus.headsign, minutes: minutes(index, bus), later: bus.later
                    ),
                    onSelect: { _ in }
                )
                // the row draws a hairline under itself; the card ends without one
                .mask { Rectangle().padding(.bottom, index == Self.buses.count - 1 ? 1 : 0) }
                .reveal(shown, delay: 0.15 + Double(index) * 0.035)
            }
        }
        .padding(.top, 10)
        .padding(.horizontal, 20)
        .padding(.bottom, DS.Space.s)
        .modifier(OnboardingCard())
        .animation(DS.Motion.snappy, value: arrived)
        .task(id: shown) {
            guard shown, !arrived else { return }
            if !reduceMotion {
                try? await Task.sleep(for: .milliseconds(900))
            }
            arrived = true
        }
    }

    /// Line 30 starts a minute further out and rolls in; with Reduce Motion
    /// it's already there.
    private func minutes(_ index: Int, _ bus: Bus) -> Int {
        index == 0 && !arrived && !reduceMotion ? bus.minutes + 1 : bus.minutes
    }
}

/// Page 3's card: line 25's two departure wheels at a fixed 9:4x, drawn with
/// the timetable drums' own rows and falloff (the real drums read the live
/// clock). The wheels snap to the next departure, then the star fills.
struct OnboardingTimetableCard: View {
    let shown: Bool
    @State private var settled = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private let color = Color.forLine(routeType: TransitMode.trolleybus.rawValue, shortName: "25")

    var body: some View {
        VStack(spacing: 18) {
            header
            Hairline()
            HStack(alignment: .top, spacing: DS.Space.l) {
                SampleWheel(
                    origin: "Disp. Clăbucet",
                    times: ["09:34", "09:39", "09:44", "09:49", "09:54"],
                    isSelected: true,
                    settled: settled
                )
                SampleWheel(
                    origin: "Snagov Nord",
                    times: ["09:29", "09:36", "09:43", "09:50", "09:58"],
                    isSelected: false,
                    settled: settled
                )
            }
            .padding(.top, DS.Space.m)
        }
        .padding(.top, 22)
        .padding(.horizontal, 20)
        .padding(.bottom, 20)
        .modifier(OnboardingCard())
        .task(id: shown) {
            guard shown, !settled else { return }
            if !reduceMotion {
                try? await Task.sleep(for: .milliseconds(800))
            }
            withAnimation(reduceMotion ? nil : .spring(duration: 0.5, bounce: 0.2)) { settled = true }
        }
    }

    private var header: some View {
        HStack(spacing: DS.Space.m) {
            LineNumber(shortName: "25", color: color, size: 34)
                .fixedSize()
            Text("\("Disp. Clăbucet") to \("Snagov Nord")")
                .font(.headline.weight(.bold))
                .foregroundStyle(Color.brandAccent)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: DS.Space.s)
            // the card takes no touches; the star plays its own haptic as it fills
            FavoriteStarButton(isFavorite: settled, color: color) {}
        }
    }
}

/// One wheel: the origin over four departures, the next one second from the
/// top as on the real drum. Before it settles it rests a departure early, so
/// settling rolls it up one row.
private struct SampleWheel: View {
    let origin: String
    /// Five departures; the wheel shows four, resting on the third.
    let times: [String]
    let isSelected: Bool
    let settled: Bool

    @ScaledMetric(relativeTo: .title) private var rowHeight: CGFloat = 44
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var resting: Int {
        settled ? 2 : 1
    }

    var body: some View {
        VStack(spacing: 6) {
            Text(verbatim: "\(origin) →")
                .font(.subheadline.weight(.bold))
                .foregroundStyle(isSelected ? AnyShapeStyle(Color.brandAccent) : AnyShapeStyle(Color.secondary.opacity(0.5)))
                .lineLimit(1)
            VStack(spacing: 0) {
                ForEach(times.compactMap(Departure.init), id: \.self) { departure in
                    DrumRow(row: .departure(departure, isPast: departure.serviceMinute < Self.nineFortyOne), rowHeight: rowHeight)
                        .visualEffect { [rowHeight, reduceMotion] content, proxy in
                            content.drumFalloff(
                                distance: (proxy.frame(in: .named(Self.space)).midY - rowHeight * 1.5) / rowHeight,
                                rowHeight: rowHeight,
                                reduceMotion: reduceMotion
                            )
                        }
                }
            }
            .offset(y: -CGFloat(resting - 1) * rowHeight)
            .frame(height: rowHeight * 4, alignment: .top)
            .clipped()
            .coordinateSpace(.named(Self.space))
        }
        .frame(maxWidth: .infinity)
    }

    private static let space = "SampleWheel"
    /// The sample clock, in minutes after midnight: what's before it is past.
    private static let nineFortyOne = 9 * 60 + 41
}

/// The sample cards' surface: the card fill with a hairline ring and a soft
/// neutral shadow under it, never a coloured glow. The shadow belongs to the
/// card's shape, not to each text on it. Laid out at Paper's 392 pt and scaled
/// down on narrower phones, so they get the same card, smaller, instead of
/// truncated rows.
private struct OnboardingCard: ViewModifier {
    private static let radius: CGFloat = 28
    private static let width: CGFloat = 392

    @State private var height: CGFloat = 0
    @State private var scale: CGFloat = 1

    func body(content: Content) -> some View {
        content
            .frame(width: Self.width)
            .background {
                RoundedRectangle(cornerRadius: Self.radius)
                    .fill(Color.cardInterior)
                    .strokeBorder(.black.opacity(0.08), lineWidth: 1)
                    .shadow(color: .black.opacity(0.08), radius: 16, y: 12)
            }
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
            .scaleEffect(scale, anchor: .top)
            // minWidth 0: the slot takes the page's width, not the wider card's
            .frame(minWidth: 0, maxWidth: .infinity)
            .frame(height: height * scale, alignment: .top)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { scale = min(1, $0 / Self.width) }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}
