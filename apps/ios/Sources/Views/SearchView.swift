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
    let onClose: () -> Void

    @State private var query = ""
    @State private var selected: RouteSelection?
    @State private var closeFeedback = false
    /// Scrolling the results tucks the dial away (keyboard-style) so the list
    /// gets the height; tapping the query bar — or clearing the query — brings
    /// it back.
    @State private var dialHidden = false

    /// The only non-digit prefixes Cluj line short names actually use.
    private let letterKeys = ["B", "M", "N", "P", "S"]

    var body: some View {
        VStack(spacing: 0) {
            closeHeader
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
                    }
                )
                .padding(.horizontal)
                .padding(.bottom, DS.Space.s)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .background(Color(.systemGroupedBackground))
        .onChange(of: query) { _, newValue in
            if newValue.isEmpty {
                withAnimation(DS.Motion.snappy) { dialHidden = false }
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
        .sensoryFeedback(.impact, trigger: closeFeedback)
        .fontDesign(.rounded)
    }

    // MARK: - Header (no nav bar — the results clip crisply at the top edge

    // instead of ghosting under bar material)

    private var closeHeader: some View {
        HStack {
            Spacer()
            Button {
                closeFeedback.toggle()
                onClose()
            } label: {
                Image(systemName: "xmark")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.secondary)
                    .frame(width: 32, height: 32)
                    .background(Color(.systemGray6), in: .circle)
            }
            .accessibilityLabel("Close search")
        }
        .padding(.horizontal)
        .padding(.vertical, DS.Space.xs)
    }

    // MARK: - Results

    private var results: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: DS.Space.s) {
                if query.isEmpty {
                    if !favoriteRoutes.isEmpty {
                        sectionHeader("Favorites")
                        cards(favoriteRoutes, section: "favorites")
                        sectionHeader("All lines").padding(.top, DS.Space.s)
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
                withAnimation(DS.Motion.snappy) { dialHidden = true }
            }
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

    private func sectionHeader(_ title: LocalizedStringKey) -> some View {
        Text(title)
            .font(.headline)
            .foregroundStyle(.secondary)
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
                withAnimation(DS.Motion.snappy) { dialHidden = false }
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
