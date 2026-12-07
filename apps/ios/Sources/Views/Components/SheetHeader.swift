import SwiftUI

/// Pinned, opaque header for the map sheets: identity on the left, the title
/// in the middle (up to two lines, unless the caller keeps it to one),
/// floating glass actions on the right. Replaces
/// the navigation bar so nothing shows through it while the content scrolls; a
/// hairline marks the edge once it does.
struct SheetHeader<Leading: View, Title: View, Trailing: View>: View {
    /// Content has scrolled under the header — shows the bottom hairline.
    let scrolled: Bool
    /// The pill form: one row, one title line, everything centred in a fixed
    /// `pillHeight`, for a sheet that is nothing but its header.
    var compact = false
    @ViewBuilder let leading: Leading
    @ViewBuilder let title: Title
    @ViewBuilder let trailing: Trailing

    var body: some View {
        if compact {
            pill
        } else {
            pinned
        }
    }

    private var pinned: some View {
        pinnedRow
            .padding(.horizontal, DS.Space.l)
            .padding(.top, DS.Space.l)
            .padding(.bottom, DS.Space.card)
            .background(Color(.systemGroupedBackground).ignoresSafeArea(edges: .top))
            .overlay(alignment: .bottom) {
                Hairline()
                    .opacity(scrolled ? 1 : 0)
                    .animation(.easeOut(duration: 0.15), value: scrolled)
            }
    }

    /// Actions pinned to the top, so a two-line title doesn't push them down:
    /// they stay concentric with the sheet's corner.
    private var pinnedRow: some View {
        HStack(alignment: .top, spacing: DS.Space.m) {
            HStack(spacing: DS.Space.card) {
                leading
                title
                    .font(.title2.weight(.semibold))
                    .lineLimit(2)
                    .minimumScaleFactor(0.85)
            }
            // a one-line title centres on the buttons
            .frame(minHeight: HeaderGlassButton.glassSize)
            Spacer(minLength: 0)
            actions
        }
    }

    private var pill: some View {
        HStack(spacing: DS.Space.card) {
            leading
            title
                .font(.title2.weight(.semibold))
                .lineLimit(1)
                .minimumScaleFactor(0.85)
            Spacer(minLength: DS.Space.m)
            actions
        }
        // text wants a touch more than a disc does from a round end
        .padding(.leading, SheetPill.inset + DS.Space.xs)
        .padding(.trailing, SheetPill.inset)
        .frame(height: SheetPill.height)
        .padding(.top, SheetPill.drawOffset)
        .background(Color(.systemGroupedBackground))
    }

    private var actions: some View {
        GlassRow {
            HStack(spacing: DS.Space.s) { trailing }
        }
    }
}

/// The pill form's metrics: the glass buttons with `inset` around them, which
/// puts them concentric with the pill's ends.
enum SheetPill {
    static let inset = DS.Space.m
    static let height = HeaderGlassButton.glassSize + 2 * inset
    /// iOS 26 draws a floating sheet `detentSlack` shorter than its detent and
    /// `drawOffset` lower than it lays the content out (measured on iOS 26.5):
    /// the pill form takes that back so its row centres in what is drawn.
    static let detentSlack: CGFloat = 10
    static let drawOffset: CGFloat = 5
    /// The pill's detent, so the drawn pill is exactly the compact header.
    static let detent = height + detentSlack
    /// Between about 110 and 75 points iOS 26 re-shapes a sheet as it shrinks:
    /// first edge-attached, then a floating pill 28 points in from every edge.
    /// A peek with content stays above the band; the header-only peek sits
    /// below it, as the pill.
    static let steadyShapeMinHeight: CGFloat = 120
}

/// Back to the screen this one was pushed from, leading a header. Absent on
/// the sheet's first screen.
struct HeaderBackButton: View {
    let action: (() -> Void)?

    var body: some View {
        if let action {
            HeaderGlassButton(systemImage: "chevron.left", action: action)
                .accessibilityLabel("Back")
        }
    }
}

/// Round glass icon button for sheet headers — the native close-button feel.
struct HeaderGlassButton: View {
    let systemImage: String
    let action: () -> Void

    /// The glass circle's diameter: the glyph frame plus the style's padding.
    static let glassSize: CGFloat = 38

    var body: some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 17, weight: .semibold))
                .frame(width: 30, height: 30)
        }
        .tint(.primary)
        .glassCircleButton()
    }
}

/// Closes the sheet with a light tap, like every close in the app.
struct HeaderCloseButton: View {
    let action: () -> Void

    @State private var tapped = false

    var body: some View {
        HeaderGlassButton(systemImage: "xmark") {
            tapped.toggle()
            action()
        }
        .sensoryFeedback(.impact, trigger: tapped)
        .accessibilityLabel("Close")
    }
}

extension View {
    /// A sheet's opaque header pinned in place of the nav bar, at its ideal
    /// height, on one slab under both its forms.
    func pinnedSheetHeader(@ViewBuilder _ header: () -> some View) -> some View {
        safeAreaInset(edge: .top, spacing: 0) {
            ZStack(alignment: .top) { header() }
                .fixedSize(horizontal: false, vertical: true)
                .background(Color(.systemGroupedBackground))
        }
    }
}
