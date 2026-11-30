import SwiftUI

/// How far an item's tab has filled: time banked so far, plus the run in
/// progress. The fill plays once, linearly, and can pause under a finger.
struct WhatsNewFill: Equatable {
    var elapsed: TimeInterval = 0
    /// When the current run started; nil while paused or done.
    var since: Date?

    func seconds(at date: Date) -> TimeInterval {
        elapsed + (since.map { date.timeIntervalSince($0) } ?? 0)
    }

    func progress(at date: Date, duration: TimeInterval) -> Double {
        duration > 0 ? min(max(seconds(at: date) / duration, 0), 1) : 1
    }
}

/// One pill per item: numbers in circles, the current one stretched to hold
/// its label, filling from the leading edge. Each pill jumps to its item.
/// Capped at the text size where four pills still hold every label on a
/// 375 pt phone.
struct WhatsNewTabs: View {
    let labels: [String]
    let selection: Int
    /// Each item's fill; only the current pill shows its own.
    let fills: [WhatsNewFill]
    let fillDuration: TimeInterval
    let onSelect: (Int) -> Void

    @State private var width: CGFloat = 0

    var body: some View {
        HStack(spacing: WhatsNewPill.spacing) {
            ForEach(labels.indices, id: \.self) { index in
                WhatsNewPill(
                    number: index + 1, label: labels[index], count: labels.count, rowWidth: width,
                    isActive: index == selection,
                    fill: fills.indices.contains(index) ? fills[index] : WhatsNewFill(),
                    fillDuration: fillDuration
                ) {
                    onSelect(index)
                }
            }
        }
        // the offered width, never the pills' own: they're sized from it
        .frame(minWidth: 0, maxWidth: .infinity)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .dynamicTypeSize(...DynamicTypeSize.large)
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
    }
}

/// A circle with its number, or, when current, a pill as wide as the row
/// leaves it with the number and label centred. Number and label are always
/// laid out; the pill's width is what changes, so switching items reads as
/// one pill sliding shut while the next slides open, its label clipped
/// inside, with no fade or scale. The fill fades with it. A label too long
/// to sit beside the number, even shrunk, takes the number's room as well:
/// the number fades as the pill opens.
private struct WhatsNewPill: View {
    static let spacing = DS.Space.s
    private static let minimumScale: CGFloat = 0.75

    let number: Int
    let label: String
    let count: Int
    let rowWidth: CGFloat
    let isActive: Bool
    let fill: WhatsNewFill
    let fillDuration: TimeInterval
    let action: () -> Void

    @ScaledMetric(relativeTo: .body) private var height: CGFloat = 52
    @ScaledMetric(relativeTo: .body) private var textSize: CGFloat = 18
    @State private var labelNaturalWidth: CGFloat = 0

    var body: some View {
        Button(action: action) {
            content
                .modifier(PillOpening(
                    openness: isActive ? 1 : 0, closed: height, open: stretched, centring: centring, inset: inset
                ))
                .frame(height: height)
                .background(alignment: .leading) {
                    ZStack(alignment: .leading) {
                        Color.cardInterior
                        progress
                            .opacity(isActive ? 1 : 0)
                    }
                }
                .clipShape(.capsule)
                .contentShape(.capsule)
        }
        .buttonStyle(.plain)
        .background(alignment: .leading) { labelMeasure }
        .accessibilityLabel(Text("\(label), \(number) of \(count)"))
        .accessibilityAddTraits(isActive ? .isSelected : [])
    }

    /// Number and label at their full width; `PillOpening` shows what fits.
    private var content: some View {
        HStack(spacing: Self.spacing) {
            Text(verbatim: "\(number)")
                .font(.system(size: textSize, weight: isActive ? .heavy : .bold))
                .frame(width: textSize)
                .opacity(isActive && dropsNumber ? 0 : 1)
            Text(verbatim: label)
                .font(.system(size: textSize, weight: .bold))
                .lineLimit(1)
                .minimumScaleFactor(Self.minimumScale)
                .frame(width: labelSlot, alignment: .leading)
        }
        .fixedSize()
        .foregroundStyle(isActive ? Color.brandDeep : .secondary)
    }

    /// Centres the number's slot in the circle.
    private var inset: CGFloat {
        (height - textSize) / 2
    }

    /// The current pill's width: the row less the circles.
    private var stretched: CGFloat {
        max((rowWidth - CGFloat(count - 1) * (height + Self.spacing)).rounded(.down), height)
    }

    /// The number's slot and the gap after it.
    private var numberRoom: CGFloat {
        textSize + Self.spacing
    }

    /// The label's room in the stretched pill, past the number.
    private var besideNumber: CGFloat {
        max(stretched - 2 * inset - numberRoom, 0)
    }

    private var dropsNumber: Bool {
        labelNaturalWidth * Self.minimumScale > besideNumber
    }

    private var labelRoom: CGFloat {
        dropsNumber ? besideNumber + numberRoom : besideNumber
    }

    /// The label's own width, shrunk only when the room is short.
    private var labelSlot: CGFloat {
        min(labelNaturalWidth, labelRoom)
    }

    /// How far the number and label move in to sit centred in the stretched
    /// pill; past the number's slot when the label takes it.
    private var centring: CGFloat {
        (labelRoom - labelSlot) / 2 - (dropsNumber ? numberRoom : 0)
    }

    /// The label's own width, measured whether or not the pill is current so
    /// the stretched layout is right on the first frame of a switch.
    private var labelMeasure: some View {
        Text(verbatim: label)
            .font(.system(size: textSize, weight: .bold))
            .lineLimit(1)
            .fixedSize()
            .hidden()
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { labelNaturalWidth = $0 }
    }

    private var progress: some View {
        TimelineView(.animation(paused: fill.since == nil)) { context in
            let done = fill.progress(at: context.date, duration: fillDuration)
            GeometryReader { proxy in
                Rectangle()
                    .fill(Color.brandAccent.opacity(0.15))
                    .frame(width: proxy.size.width * done)
            }
        }
    }
}

/// A pill between its circle (`openness` 0) and its stretched width (1), as
/// one animatable value: each frame lays out the width and the content's
/// slide from it, so the label clips at the trailing edge, short of the
/// rounded end, and never jumps.
private struct PillOpening: ViewModifier, Animatable {
    var openness: CGFloat
    let closed: CGFloat
    let open: CGFloat
    let centring: CGFloat
    let inset: CGFloat

    var animatableData: CGFloat {
        get { openness }
        set { openness = newValue }
    }

    func body(content: Content) -> some View {
        let width = closed + (open - closed) * openness
        content
            .offset(x: centring * openness)
            .frame(width: max(width - 2 * inset, 0), alignment: .leading)
            .clipped()
            .padding(.horizontal, inset)
    }
}
