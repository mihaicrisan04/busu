import SwiftUI

/// Dial-a-line search shown in the bottom-right search tab. A keypad builds a
/// query; matching lines update live above it as premium tappable cards.
/// Matching is fuzzy and order-independent — typing "31M" finds "M31". Picking a
/// line opens its detail cover in place (same as the Schedules tab), so closing
/// it returns to the query; "View on map" inside the cover jumps to the map.
/// A Lines | Stations switch on top swaps the keypad for a station name search.
struct SearchView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    /// "View on map" tapped inside the detail cover — the cover is already
    /// dismissed; the host switches to the map with the line selected.
    let onShowMap: (RouteSelection) -> Void
    /// A bus tapped in a found station's sheet — the host shows it on the map.
    let onShowArrival: (StopArrival) -> Void

    private enum Mode {
        case lines, stations
    }

    @State private var mode = Mode.lines
    @State private var station: PlainStop?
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
    /// Every keystroke reshapes the list, so it starts again from the top —
    /// otherwise a few matches can sit above a list scrolled further down.
    @State private var resultsPosition = ScrollPosition(edge: .top)

    /// The only non-digit prefixes Cluj line short names actually use.
    private let letterKeys = ["B", "M", "N", "P", "S"]

    /// Fast ease-out for the dial show/hide — it must keep up with the scroll
    /// gesture, not trail it on a long spring.
    private let dialAnimation: Animation = .easeOut(duration: 0.2)

    /// How far above the results' top edge rows stay visible while fading —
    /// roughly the status-bar strip.
    private let statusBarFade: CGFloat = 64

    private let queryBarHeight: CGFloat = 48
    /// The query bar floats over the list's bottom edge, this far above the pad.
    private let queryBarInset = DS.Space.s
    /// Rows run under the query bar and dissolve over this distance, reaching
    /// nothing at the bar's middle — the list slides under the query and is gone.
    private let bottomFade: CGFloat = 72
    /// Where the fade lands: the bar's lower half plus its inset stay fully clear.
    private var fadeTail: CGFloat {
        queryBarHeight / 2 + queryBarInset
    }

    var body: some View {
        VStack(spacing: 0) {
            modePicker
            switch mode {
            case .lines:
                lineSearch
            case .stations:
                StationSearchView { station = $0 }
            }
        }
        .background(Color(.systemGroupedBackground))
        .stationSheet($station, from: .search, onSelectArrival: onShowArrival)
        .sensoryFeedback(.selection, trigger: mode)
        .fontDesign(.rounded)
    }

    /// Opaque and above the results, which draw past their top edge.
    private var modePicker: some View {
        Picker("Search", selection: $mode) {
            Text("Lines").tag(Mode.lines)
            Text("Stations").tag(Mode.stations)
        }
        .pickerStyle(.segmented)
        .labelsHidden()
        .padding(.horizontal)
        .padding(.vertical, DS.Space.s)
        .background(Color(.systemGroupedBackground).ignoresSafeArea(edges: .top))
        .zIndex(1)
    }

    private var lineSearch: some View {
        VStack(spacing: 0) {
            results
                .overlay(alignment: .bottom) { queryBar }
            dialSlot
        }
        .onChange(of: query) { _, newValue in
            resultsPosition.scrollTo(edge: .top)
            if newValue.isEmpty {
                withAnimation(dialAnimation) { dialHidden = false }
            }
        }
        // a query that stays fruitless for a moment is a line people expect
        // but can't find — not every keystroke on the way to a real one
        .task(id: query) {
            guard !query.isEmpty, !repository.routes.isEmpty, matches.isEmpty else { return }
            try? await Task.sleep(for: .seconds(2))
            if !Task.isCancelled {
                Telemetry.track(.searchNoResults(query: query))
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
    }

    // MARK: - Dial slot

    /// The pad lives in a slot that clips at the tab bar edge. Hiding it — by
    /// drag, chevron or scroll — shrinks the slot while the pad stays anchored
    /// to its top, so the keys always slide under the edge instead of drifting
    /// across the glass tab bar; the freed height goes back to the results live.
    private var dialSlot: some View {
        ZStack(alignment: .top) {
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
                .transition(.identity)
            }
        }
        // full width even while empty — otherwise the slot widens from zero as
        // the pad appears and every key stretches in sideways
        .frame(maxWidth: .infinity)
        .frame(height: dialHidden || dialHeight == 0 ? nil : max(dialHeight - dialDrag, 0), alignment: .top)
        .clipped()
    }

    // MARK: - Results (headerless — rows fade out at both edges)

    private var results: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: DS.Space.s) {
                if !repository.hasLines {
                    if repository.isOffline {
                        offline
                    } else {
                        LineCardsSkeleton()
                    }
                } else if query.isEmpty {
                    ListSectionHeader(title: "Favorites")
                    if favoriteRoutes.isEmpty {
                        StatusView.noFavorites
                    } else {
                        cards(favoriteRoutes, section: "favorites")
                    }
                    ListSectionHeader(title: "All lines").padding(.top, DS.Space.s)
                    cards(matches, section: "all")
                } else if matches.isEmpty {
                    noMatches
                } else {
                    cards(matches, section: "results")
                }
            }
            .padding([.horizontal, .top])
            .padding(.bottom, fadeTail + bottomFade + DS.Space.s)
            .animation(Skeleton.crossfade, value: repository.hasLines)
        }
        .frame(maxHeight: .infinity)
        .scrollPosition($resultsPosition)
        .onScrollPhaseChange { _, newPhase, context in
            let scrollable = context.geometry.contentSize.height > context.geometry.containerSize.height
            if newPhase == .interacting, scrollable {
                withAnimation(dialAnimation) { dialHidden = true }
            }
        }
        .scrollClipDisabled()
        // rows keep drawing above the top edge — under the status bar — and
        // dissolve there instead of hard-clipping; at the bottom they fade out
        // under the query bar and are gone by its middle
        .mask {
            VStack(spacing: 0) {
                LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)
                    .frame(height: statusBarFade)
                Color.black
                LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .bottom)
                    .frame(height: bottomFade)
                Color.clear
                    .frame(height: fadeTail)
            }
            .padding(.top, -statusBarFade)
        }
        // unclipped rows keep being laid out under the query bar, the pad and
        // the tab bar; the mask hides them but doesn't stop taps — this does
        .contentShape(.rect)
    }

    /// Favourites also appear under "All lines", so a bare routeId would repeat
    /// inside the one LazyVStack — duplicate identities make lazy rows vanish
    /// while scrolling. The section prefix keeps every row id unique.
    private func cards(_ routes: [Route], section: String) -> some View {
        ForEach(routes.map { CardEntry(id: "\(section)-\($0.routeId)", route: $0) }) { entry in
            LineCard(route: entry.route) {
                selected = RouteSelection(route: entry.route)
                Telemetry.track(.searchLineSelected(query: query, line: entry.route.shortName))
            }
        }
    }

    private struct CardEntry: Identifiable {
        let id: String
        let route: Route
    }

    private var noMatches: some View {
        StatusView.noMatch(query)
            // a new query is a new answer: re-run the entrance
            .id(query)
    }

    private var offline: some View {
        StatusView.offline {
            Task { await repository.recover() }
        }
    }

    // MARK: - Query bar

    /// The query as free text on the page — no box — floating over the list's
    /// bottom edge, where the rows have already dissolved beneath it.
    private var queryBar: some View {
        Text(query.isEmpty ? String(localized: "Type a line") : query)
            .font(.system(size: 24, weight: .semibold, design: .rounded))
            .foregroundStyle(query.isEmpty ? .secondary : .primary)
            .padding(.horizontal, 44)
            .frame(maxWidth: .infinity)
            .frame(height: queryBarHeight)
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
            .padding(.bottom, queryBarInset)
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

    private var favoriteRoutes: [Route] {
        favorites.listed.compactMap { repository.route(for: $0.routeId) }
    }

    private var matches: [Route] {
        let base = repository.routes.sorted {
            $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending
        }
        return RouteMatching.filter(base, query: query)
    }
}

/// `LineCard`'s geometry in blocks — what Search shows until the lines sync.
struct LineCardsSkeleton: View {
    var count = 8

    var body: some View {
        SkeletonRows(count: count) { index in
            HStack(spacing: DS.Space.card) {
                SkeletonLineNumber(size: 28, index: index)
                    .frame(width: 64, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                    SkeletonText(font: .caption, height: 8, width: index.isMultiple(of: 2) ? 40 : 64)
                }
                Spacer(minLength: DS.Space.s)
            }
            .padding(.horizontal, DS.Space.card)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
        }
    }
}
