import SwiftUI

/// Dial-a-line search shown in the bottom-right search tab. A keypad builds a
/// query; matching lines update live above it as premium tappable cards.
/// Matching is fuzzy and order-independent — typing "31M" finds "M31". A
/// Lines | Stations switch on top, or a sideways swipe, swaps the keypad for a
/// station name search.
/// A picked line or station opens on the map; the query stays for coming back.
struct SearchView: View {
    @Environment(TransitDataRepository.self) private var repository
    @EnvironmentObject private var favorites: FavoritesManager
    /// A found line tapped — the host opens it on the map.
    let onShowLine: (Route) -> Void
    /// A found station tapped — the host opens it on the map.
    let onShowStation: (PlainStop) -> Void
    /// Lines or Stations; the host owns it so "Find a station" can open Stations.
    @Binding var mode: Mode
    /// Bumped when Search is tapped again while open: the page's input opens.
    let retaps: Int

    enum Mode {
        case lines, stations
    }

    @State private var query: String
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
    @State private var matchCache = LineMatchCache()

    /// The only non-digit prefixes Cluj line short names actually use.
    private let letterKeys = ["B", "M", "N", "P", "S"]

    /// Fast ease-out for the dial show/hide — it must keep up with the scroll
    /// gesture, not trail it on a long spring.
    private let dialAnimation: Animation = .easeOut(duration: 0.2)

    /// The page the pager rests on, or is passing over mid-swipe.
    @State private var page: Mode?
    /// The page the pager last came to rest on, nil while a switch tap
    /// slides it: the keyboard and VoiceOver only follow a settled page.
    @State private var settled: Mode?
    /// Read only by the switch, so a swipe redraws the switch alone.
    @State private var progress: PagerProgress
    /// The pages run under the keyboard; only Stations, the page it types
    /// into, lifts its field above it.
    @State private var pageBottom: CGFloat = 0
    @State private var visibleBottom: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(
        onShowLine: @escaping (Route) -> Void,
        onShowStation: @escaping (PlainStop) -> Void,
        mode: Binding<Mode>,
        retaps: Int = 0,
        initialQuery: String = ""
    ) {
        self.onShowLine = onShowLine
        self.onShowStation = onShowStation
        _mode = mode
        self.retaps = retaps
        _query = State(initialValue: initialQuery)
        _page = State(initialValue: mode.wrappedValue)
        _settled = State(initialValue: mode.wrappedValue)
        _progress = State(initialValue: PagerProgress(mode.wrappedValue == .lines ? 0 : 1))
    }

    var body: some View {
        let _: Void = RenderProbe.hit("SearchView")
        VStack(spacing: 0) {
            modeSwitch
            pager
        }
        // where the keyboard leaves the screen visible
        .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { visibleBottom = $0 }
        .background(Color(.systemGroupedBackground))
        .sensoryFeedback(.selection, trigger: mode)
        .fontDesign(.rounded)
    }

    /// Opaque, so rows the list stops drawing under it never show through.
    private var modeSwitch: some View {
        SearchModeSwitch(progress: progress) { mode = $0 }
            .padding(.horizontal)
            .padding(.top, DS.Space.s)
            // ends at the switch's own bottom edge, so rows slide under the switch
            .background(Color(.systemGroupedBackground).ignoresSafeArea(edges: .top))
            .zIndex(1)
    }

    /// Both pages side by side, built once, so each shows as it was left.
    /// A swipe moves `mode` once the pager settles; the switch or the host
    /// moving `mode` slides the pager there.
    private var pager: some View {
        ScrollView(.horizontal) {
            HStack(spacing: 0) {
                lineSearch
                    .containerRelativeFrame(.horizontal)
                    .accessibilityHidden(settled != .lines)
                    .id(Mode.lines)
                StationSearchView(isActive: settled == .stations, retaps: retaps, onSelect: onShowStation)
                    .padding(.bottom, max(pageBottom - visibleBottom, 0))
                    .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { pageBottom = $0 }
                    .containerRelativeFrame(.horizontal)
                    .accessibilityHidden(settled != .stations)
                    .id(Mode.stations)
            }
            .scrollTargetLayout()
        }
        .scrollTargetBehavior(.paging)
        // mid-swipe, the dial page stays laid out full height under the
        // keyboard instead of squeezing above it
        .ignoresSafeArea(.keyboard)
        .scrollPosition(id: $page)
        .scrollIndicators(.hidden)
        .onScrollGeometryChange(for: CGFloat.self) { geo in
            geo.containerSize.width > 0 ? geo.contentOffset.x / geo.containerSize.width : 0
        } action: { _, value in
            progress.value = value
        }
        .onScrollPhaseChange { _, phase in
            if phase == .idle, let page {
                settled = page
                mode = page
            }
        }
        .onChange(of: mode) { _, mode in
            guard page != mode else { return }
            if reduceMotion {
                page = mode
                settled = mode
            } else {
                settled = nil
                withAnimation(.smooth(duration: 0.3), completionCriteria: .logicallyComplete) {
                    page = mode
                } completion: {
                    settled = mode
                }
            }
        }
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
        .onChange(of: retaps) {
            if settled == .lines {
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
        .sensoryFeedback(.selection, trigger: query)
        // barely-there taps: when the dial settles hidden/shown (chevron key,
        // drag commit, scroll tuck, raise), and when a live drag crosses the
        // commit threshold either way — but not on the post-release reset
        .sensoryFeedback(.impact(weight: .light, intensity: 0.4), trigger: dialHidden)
        .sensoryFeedback(.impact(weight: .light, intensity: 0.3), trigger: dragPastBreakpoint) { _, _ in dialDrag > 0 }
    }
}

extension SearchView {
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
        let matches = matches
        return ScrollView {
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
            .padding(.horizontal)
            .padding(.top, SearchChrome.resultsTopInset)
            .padding(.bottom, SearchChrome.resultsBottomInset(barHeight: SearchChrome.queryBarHeight))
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
        .searchResultsFade(barHeight: SearchChrome.queryBarHeight)
    }

    /// Favourites also appear under "All lines", so a bare routeId would repeat
    /// inside the one LazyVStack — duplicate identities make lazy rows vanish
    /// while scrolling. The section prefix keeps every row id unique.
    private func cards(_ routes: [Route], section: String) -> some View {
        ForEach(routes.map { CardEntry(id: "\(section)-\($0.routeId)", route: $0) }) { entry in
            LineCard(route: entry.route) {
                Telemetry.track(.searchLineSelected(query: query, line: entry.route.shortName))
                onShowLine(entry.route)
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
            .font(SearchChrome.queryFont)
            .foregroundStyle(query.isEmpty ? .secondary : .primary)
            .padding(.horizontal, 44)
            .frame(maxWidth: .infinity)
            .frame(height: SearchChrome.queryBarHeight)
            .overlay(alignment: .trailing) {
                if !query.isEmpty {
                    ClearQueryButton(query: $query)
                }
            }
            .padding(.horizontal)
            .padding(.bottom, SearchChrome.queryBarInset)
            .contentShape(.rect)
            .onTapGesture {
                withAnimation(dialAnimation) { dialHidden = false }
            }
            .gesture(VerticalPan(onChange: dialDragged, onEnd: dialDragEnded))
            .accessibilityAddTraits(.isButton)
            .accessibilityHint("Shows the keypad")
    }

    /// Drag the query bar to move the dial like the system keyboard: down past
    /// half the pad's height (or a quick flick) tucks it away, anything less
    /// springs back; a short upward pull raises it while hidden. Window
    /// coordinates are load-bearing: the bar itself moves with the shrinking
    /// layout, so a local translation feeds back into itself and jitters.
    private func dialDragged(_ translation: CGFloat) {
        if dialHidden {
            if translation < -24 {
                withAnimation(dialAnimation) { dialHidden = false }
            }
        } else {
            dialDrag = max(translation, 0)
            dragPastBreakpoint = dialDrag > dialHeight / 2
        }
    }

    private func dialDragEnded(_ velocity: CGFloat?) {
        guard !dialHidden else { return }
        let hides = velocity.map { dragPastBreakpoint || $0 > 500 } ?? false
        withAnimation(dialAnimation) {
            dialHidden = hides
            dialDrag = 0
        }
        dragPastBreakpoint = false
    }

    // MARK: - Matching

    private var favoriteRoutes: [Route] {
        favorites.listed.compactMap { repository.route(for: $0.routeId) }
    }

    private var matches: [Route] {
        matchCache.matches(in: repository.routes, query: query)
    }
}

/// The lines matching the query, worked out once per query: dragging the
/// keypad redraws this screen every frame, and sorting every line by name is
/// too slow for that. A reference held in `@State`, so reading it in `body`
/// never invalidates anything.
private final class LineMatchCache {
    private var routes: [Route] = []
    private var sorted: [Route] = []
    private var query: String?
    private var matches: [Route] = []

    func matches(in routes: [Route], query: String) -> [Route] {
        if routes != self.routes {
            self.routes = routes
            sorted = routes.sorted { $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending }
            self.query = nil
        }
        if query != self.query {
            self.query = query
            matches = RouteMatching.filter(sorted, query: query)
        }
        return matches
    }
}
