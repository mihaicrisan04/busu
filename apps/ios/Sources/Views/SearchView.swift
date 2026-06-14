import SwiftUI

/// Dial-a-line search shown in the bottom-right search tab. A keypad builds a
/// query; matching lines update live above it. Matching is fuzzy and
/// order-independent — typing "31M" finds "M31". Picking a line hands it back
/// via `onSelect`; the parent switches to the map and selects it.
struct SearchView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    let onSelect: (LocalRoute) -> Void
    let onClose: () -> Void

    @State private var query = ""
    @State private var closeFeedback = false

    // The only non-digit prefixes Cluj line short names actually use.
    private let letterKeys = ["B", "M", "N", "P", "S"]
    private let columns = [GridItem(.adaptive(minimum: 64), spacing: 12)]

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                results
                Divider()
                queryBar
                DialPad(
                    letterKeys: letterKeys,
                    onKey: { query.append($0) },
                    onDelete: { if !query.isEmpty { query.removeLast() } }
                )
                .padding(.horizontal)
                .padding(.bottom, 12)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Search")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        closeFeedback.toggle()
                        onClose()
                    } label: {
                        Image(systemName: "xmark")
                    }
                    .accessibilityLabel("Close search")
                }
            }
        }
        .sensoryFeedback(.selection, trigger: query)
        .sensoryFeedback(.impact, trigger: closeFeedback)
        .fontDesign(.rounded)
    }

    // MARK: - Results

    private var results: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                if query.isEmpty {
                    if !favorites.favorites.isEmpty {
                        favoritesSection
                    }
                    lineSection(title: "All lines", routes: matches)
                } else if matches.isEmpty {
                    noMatches
                } else {
                    lineSection(title: nil, routes: matches)
                }
            }
            .padding()
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(maxHeight: .infinity)
    }

    private var favoritesSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            sectionHeader("Favorites")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 12) {
                    ForEach(favorites.favorites, id: \.routeId) { fav in
                        LineBadge(shortName: fav.shortName, color: fav.color) {
                            selectFavorite(fav)
                        }
                    }
                }
                .padding(.horizontal, 1)
            }
        }
    }

    private func lineSection(title: String?, routes: [LocalRoute]) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            if let title {
                sectionHeader(title)
            }
            LazyVGrid(columns: columns, alignment: .leading, spacing: 12) {
                ForEach(routes, id: \.routeId) { route in
                    LineBadge(shortName: route.shortName, color: route.color) {
                        onSelect(route)
                    }
                }
            }
        }
    }

    private func sectionHeader(_ title: String) -> some View {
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
        HStack(spacing: 12) {
            Text(query.isEmpty ? "Type a line" : query)
                .font(.system(size: 24, weight: .semibold, design: .rounded))
                .foregroundStyle(query.isEmpty ? .secondary : .primary)
                .animation(.none, value: query)
            Spacer()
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
    }

    // MARK: - Matching (fuzzy, order-independent)

    private var matches: [LocalRoute] {
        let q = query.uppercased()
        guard !q.isEmpty else {
            return repository.routes.sorted {
                $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending
            }
        }
        return repository.routes
            .filter { containsChars(of: q, in: $0.shortName.uppercased()) }
            .sorted {
                let (a, b) = ($0.shortName.uppercased(), $1.shortName.uppercased())
                let (ra, rb) = (relevance(a, q), relevance(b, q))
                if ra != rb { return ra < rb }
                return $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending
            }
    }

    /// True when every character of `query` (with multiplicity) appears in
    /// `name`, regardless of order — so "31M" matches "M31".
    private func containsChars(of query: String, in name: String) -> Bool {
        var counts: [Character: Int] = [:]
        for c in name {
            counts[c, default: 0] += 1
        }
        for c in query {
            guard let remaining = counts[c], remaining > 0 else { return false }
            counts[c] = remaining - 1
        }
        return true
    }

    /// Lower is better: exact, then prefix, then same-length (anagram, e.g.
    /// 31M→M31), then everything else.
    private func relevance(_ name: String, _ query: String) -> Int {
        if name == query { return 0 }
        if name.hasPrefix(query) { return 1 }
        if name.count == query.count { return 2 }
        return 3
    }

    private func selectFavorite(_ fav: FavoriteRoute) {
        if let route = repository.route(for: fav.routeId) {
            onSelect(route)
        }
    }
}

private struct LineBadge: View {
    let shortName: String
    let color: Color
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(shortName)
                .font(.system(size: 18, weight: .bold, design: .rounded))
                .foregroundStyle(.white)
                .frame(width: 64, height: 52)
                .background(color, in: .rect(cornerRadius: 13))
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Line \(shortName)")
    }
}
