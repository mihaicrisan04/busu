import SwiftUI

/// Dial-a-line search shown in the bottom-right search tab. A keypad builds a
/// query; matching lines update live above it as premium tappable cards.
/// Matching is fuzzy and order-independent — typing "31M" finds "M31". Picking a
/// line opens its detail cover in place (same as the Schedules tab), so closing
/// it returns to the query; "View on map" inside the cover jumps to the map.
struct SearchView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    /// "View on map" tapped inside the detail cover — the cover is already
    /// dismissed; the host switches to the map with the line selected.
    let onShowMap: (RouteSelection) -> Void

    @State private var query = ""
    @State private var selected: RouteSelection?
    /// Scrolling the results tucks the dial away (keyboard-style) so the list
    /// gets the height; tapping the query bar — or clearing the query — brings
    /// it back.
    @State private var dialHidden = false
    /// Live drag offset while pulling the dial down from the query bar; the pad
    /// follows the finger and commits or springs back on release.
    @State private var dialDrag: CGFloat = 0
    @State private var dialHeight: CGFloat = 0
    /// Crossing the commit threshold mid-drag ticks once each way.
    @State private var dragPastBreakpoint = false

    /// The only non-digit prefixes Cluj line short names actually use.
    private let letterKeys = ["B", "M", "N", "P", "S"]

    /// Fast ease-out for the dial show/hide — it must keep up with the scroll
    /// gesture, not trail it on a long spring.
    private let dialAnimation: Animation = .easeOut(duration: 0.2)

    /// How far above the results' top edge rows stay visible while fading —
    /// roughly the status-bar strip.
    private let statusBarFade: CGFloat = 64

    var body: some View {
        VStack(spacing: 0) {
            results
            Divider()
            queryBar
            if !dialHidden {
                DialPad(
                    letterKeys: letterKeys,
                    onKey: { query.append($0) },
                    onDelete: {
                        if !query.isEmpty {
                            query.removeLast()
                        }
                    },
                    onDismiss: {
                        withAnimation(dialAnimation) { dialHidden = true }
                    }
                )
                .padding(.horizontal)
                .padding(.bottom, DS.Space.s)
                .onGeometryChange(for: CGFloat.self, of: { $0.size.height }) { dialHeight = $0 }
                // the slot shrinks with the drag while the pad stays anchored to
                // its top: keys track the finger 1:1 (layout already moves the
                // slot down), the overflow clips at the bottom edge, and the
                // freed height goes back to the results live
                .frame(height: dialHeight == 0 ? nil : max(dialHeight - dialDrag, 0), alignment: .top)
                .clipped()
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .background(Color(.systemGroupedBackground))
        .onChange(of: query) { _, newValue in
            if newValue.isEmpty {
                withAnimation(dialAnimation) { dialHidden = false }
            }
        }
        .fullScreenCover(item: $selected) { selection in
            LineDetailView(
                selection: selection,
                onShowMap: { selection in
                    selected = nil // dismiss the cover stack before leaving the tab
                    onShowMap(selection)
                }
            ) { selected = nil }
        }
        .sensoryFeedback(.selection, trigger: query)
        .sensoryFeedback(.selection, trigger: selected?.routeId)
        // barely-there taps: when the dial settles hidden/shown (chevron key,
        // drag commit, scroll tuck, raise), and when a live drag crosses the
        // commit threshold either way — but not on the post-release reset
        .sensoryFeedback(.impact(weight: .light, intensity: 0.4), trigger: dialHidden)
        .sensoryFeedback(.impact(weight: .light, intensity: 0.3), trigger: dragPastBreakpoint) { _, _ in dialDrag > 0 }
        .fontDesign(.rounded)
    }

    // MARK: - Results (headerless — rows clip at the top safe-area edge)

    private var results: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: DS.Space.s) {
                if query.isEmpty {
                    if !favoriteRoutes.isEmpty {
                        ListSectionHeader(title: "Favorites")
                        cards(favoriteRoutes, section: "favorites")
                        ListSectionHeader(title: "All lines").padding(.top, DS.Space.s)
                    }
                    cards(matches, section: "all")
                } else if matches.isEmpty {
                    noMatches
                } else {
                    cards(matches, section: "results")
                }
            }
            .padding()
        }
        .frame(maxHeight: .infinity)
        .onScrollPhaseChange { _, newPhase, context in
            let scrollable = context.geometry.contentSize.height > context.geometry.containerSize.height
            if newPhase == .interacting, scrollable {
                withAnimation(dialAnimation) { dialHidden = true }
            }
        }
        .scrollClipDisabled()
        // rows keep drawing above the top edge — under the status bar — and
        // dissolve there instead of hard-clipping; the mask re-clips every
        // other edge
        .mask {
            VStack(spacing: 0) {
                LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)
                    .frame(height: statusBarFade)
                Color.black
            }
            .padding(.top, -statusBarFade)
        }
    }

    /// Favourites also appear under "All lines", so a bare routeId would repeat
    /// inside the one LazyVStack — duplicate identities make lazy rows vanish
    /// while scrolling. The section prefix keeps every row id unique.
    private func cards(_ routes: [LocalRoute], section: String) -> some View {
        ForEach(routes.map { CardEntry(id: "\(section)-\($0.routeId)", route: $0) }) { entry in
            LineCard(route: entry.route) { selected = RouteSelection(route: entry.route) }
        }
    }

    private struct CardEntry: Identifiable {
        let id: String
        let route: LocalRoute
    }

    private var noMatches: some View {
        ContentUnavailableView(
            "No line “\(query)”",
            systemImage: "magnifyingglass",
            description: Text("No line matches those keys. Try different ones.")
        )
        .frame(maxWidth: .infinity)
        .padding(.top, 40)
    }

    // MARK: - Query bar

    private var queryBar: some View {
        Text(query.isEmpty ? String(localized: "Type a line") : query)
            .font(.system(size: 24, weight: .semibold, design: .rounded))
            .foregroundStyle(query.isEmpty ? .secondary : .primary)
            .padding(.horizontal, 44)
            .frame(maxWidth: .infinity)
            .overlay(alignment: .trailing) {
                if !query.isEmpty {
                    Button { query = "" } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title3)
                            .foregroundStyle(.secondary)
                    }
                    .accessibilityLabel("Clear")
                }
            }
            .padding(.horizontal)
            .padding(.vertical, 12)
            .contentShape(.rect)
            .onTapGesture {
                withAnimation(dialAnimation) { dialHidden = false }
            }
            .gesture(dialDragGesture)
            .accessibilityAddTraits(.isButton)
            .accessibilityHint("Shows the keypad")
    }

    /// Drag the query bar to move the dial like the system keyboard: down past
    /// half the pad's height (or a quick flick) tucks it away, anything less
    /// springs back; a short upward pull raises it while hidden. Global
    /// coordinate space is load-bearing: the bar itself moves with the shrinking
    /// layout, so a local-space translation feeds back into itself and jitters.
    private var dialDragGesture: some Gesture {
        DragGesture(minimumDistance: 5, coordinateSpace: .global)
            .onChanged { value in
                if dialHidden {
                    if value.translation.height < -24 {
                        withAnimation(dialAnimation) { dialHidden = false }
                    }
                } else {
                    dialDrag = max(value.translation.height, 0)
                    dragPastBreakpoint = dialDrag > dialHeight / 2
                }
            }
            .onEnded { value in
                guard !dialHidden else { return }
                let flungDown = value.velocity.height > 500
                withAnimation(dialAnimation) {
                    if dragPastBreakpoint || flungDown {
                        dialHidden = true
                    }
                    dialDrag = 0
                }
                dragPastBreakpoint = false
            }
    }

    // MARK: - Matching

    private var favoriteRoutes: [LocalRoute] {
        favorites.favorites.compactMap { repository.route(for: $0.routeId) }
    }

    private var matches: [LocalRoute] {
        let base = repository.routes.sorted {
            $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending
        }
        return RouteMatching.filter(base, query: query)
    }
}
