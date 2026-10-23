import SwiftUI

/// Pinned, opaque header for the map sheets: identity on the left, the title
/// in the middle (up to two lines — stop names run long), floating glass
/// actions on the right. Replaces the navigation bar so nothing shows through
/// it while the content scrolls; a hairline marks the edge once it does.
struct SheetHeader<Leading: View, Title: View, Trailing: View>: View {
    /// Content has scrolled under the header — shows the bottom hairline.
    let scrolled: Bool
    @ViewBuilder let leading: Leading
    @ViewBuilder let title: Title
    @ViewBuilder let trailing: Trailing

    var body: some View {
        HStack(spacing: DS.Space.card) {
            leading
            title
                .font(.title2.weight(.semibold))
                .lineLimit(2)
                .minimumScaleFactor(0.85)
            Spacer(minLength: DS.Space.m)
            actions.hidden() // holds the width; the visible copy is pinned below
        }
        // pinned to the top corner, so a two-line title doesn't push the
        // buttons down: they stay concentric with the sheet's corner
        .overlay(alignment: .topTrailing) { actions }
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

    private var actions: some View {
        GlassRow {
            HStack(spacing: DS.Space.s) { trailing }
        }
    }
}

/// Round glass icon button for sheet headers — the native close-button feel.
struct HeaderGlassButton: View {
    let systemImage: String
    var tint: Color = .primary
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: 17, weight: .semibold))
                .frame(width: 30, height: 30)
        }
        .tint(tint)
        .glassCircleButton()
    }
}
