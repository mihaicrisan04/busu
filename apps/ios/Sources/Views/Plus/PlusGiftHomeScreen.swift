import SwiftUI
import WidgetKit

/// A slice of a Home Screen at 9:41: the station widget, the small line widget
/// and the Busu icon among blank ones. Decorative; drawn on a 440 pt phone's
/// grid (364 wide) and scaled to `width`.
struct PlusGiftHomeScreen: View {
    var width: CGFloat = 330
    /// False holds the widgets back; turning it true raises them one by one
    /// (a plain fade with Reduce Motion).
    var isRevealed = true

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// The live minutes have ticked down to the sample's; they start a minute
    /// out and roll in once the widgets are up.
    @State private var settled: Bool

    /// How long the widgets take to rise, for what reveals after them.
    static let revealDuration = 0.35

    init(width: CGFloat = 330, isRevealed: Bool = true) {
        self.width = width
        self.isRevealed = isRevealed
        _settled = State(initialValue: isRevealed)
    }

    private static let gridWidth = StationWidgetPreview.points(.medium).width
    private static let small: CGFloat = 170
    private static let rowGap: CGFloat = 20
    private static let icon: CGFloat = 68
    private static let iconRadius: CGFloat = 15
    /// Each piece comes in this long after the one before it.
    private static let stagger = 0.04

    var body: some View {
        let scale = width / Self.gridWidth
        let height = StationWidgetPreview.points(.medium).height + Self.rowGap + Self.small
        VStack(spacing: Self.rowGap) {
            StationWidgetPreview(station: settled || reduceMotion ? .unirii : .unirii.earlier(by: 1))
                .widgetShadow()
                .reveal(isRevealed)
            HStack(spacing: 0) {
                lineWidget
                    .reveal(isRevealed, delay: Self.stagger)
                Spacer(minLength: 0)
                icons
                    .reveal(isRevealed, delay: 2 * Self.stagger)
            }
        }
        .frame(width: Self.gridWidth, height: height, alignment: .top)
        .scaleEffect(scale, anchor: .topLeading)
        .frame(width: width, height: height * scale, alignment: .topLeading)
        .accessibilityHidden(true)
        .task(id: isRevealed) {
            guard isRevealed, !settled else { return }
            try? await Task.sleep(for: .seconds(Self.revealDuration))
            withAnimation(DS.Motion.snappy) { settled = true }
        }
    }

    private var lineWidget: some View {
        BoardView(entry: WidgetSamples.line25(.systemSmall), family: .systemSmall)
            .widgetCard(width: Self.small, height: Self.small)
            .widgetShadow()
    }

    private var icons: some View {
        let gap = Self.small - 2 * Self.icon
        return Grid(horizontalSpacing: gap, verticalSpacing: gap) {
            GridRow {
                BusuIcon(size: Self.icon, cornerRadius: Self.iconRadius)
                blankIcon
            }
            GridRow {
                blankIcon
                blankIcon
            }
        }
    }

    private var blankIcon: some View {
        RoundedRectangle(cornerRadius: Self.iconRadius, style: .continuous)
            .fill(Color(.systemGray5))
            .frame(width: Self.icon, height: Self.icon)
    }
}
