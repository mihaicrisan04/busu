import SwiftUI

/// Search's Stations mode: starred stations then every station until a name
/// is typed, then the matches, each with the lines that stop there. The name
/// field floats over the bottom edge like the line query, on the system
/// keyboard. Picking a station opens its arrivals sheet.
struct StationSearchView: View {
    let onSelect: (PlainStop) -> Void

    @EnvironmentObject private var repository: TransitDataRepository
    @Environment(FavoriteStationsStore.self) private var favoriteStations
    @State private var query = ""
    /// Lines per stop for every station, fetched in one batch the repository caches.
    @State private var lines: [Int: [ConnectingRoute]] = [:]
    /// Every station by name, built once per load instead of on every keystroke.
    @State private var all: [StationResult] = []
    @FocusState private var focused: Bool
    /// A new query starts the list again from the top.
    @State private var position = ScrollPosition(edge: .top)

    private var isQueryEmpty: Bool {
        query.trimmingCharacters(in: .whitespaces).isEmpty
    }

    private var matches: [StationResult] {
        StationMatching.results(StationMatching.filter(repository.allStops, query: query), lines: lines)
    }

    private var starred: [StationResult] {
        favoriteStations.listed.compactMap { favorite in
            all.first { $0.stop.stopId == favorite.stopId }
        }
    }

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: DS.Space.s) { content }
                .padding([.horizontal, .top])
                .padding(.bottom, SearchChrome.resultsBottomInset)
                .animation(Skeleton.crossfade, value: repository.allStops.isEmpty)
        }
        .frame(maxHeight: .infinity)
        .scrollDismissesKeyboard(.immediately)
        .scrollPosition($position)
        .searchResultsFade()
        .overlay(alignment: .bottom) { field }
        .onChange(of: query) { position.scrollTo(edge: .top) }
        .task(id: repository.allStops.count) {
            guard !repository.allStops.isEmpty else { return }
            listAll() // names first; the lines fill in when they arrive
            lines = await repository.fetchStopRoutes(stopIds: repository.allStops.map(\.stopId)) ?? lines
            listAll()
        }
        .onAppear { focused = true }
        .sensoryFeedback(.selection, trigger: query)
    }

    private func listAll() {
        all = StationMatching.results(StationMatching.sortedByName(repository.allStops), lines: lines)
    }

    @ViewBuilder
    private var content: some View {
        if repository.allStops.isEmpty {
            if repository.isOffline {
                StatusView.offline { Task { await repository.recover() } }
            } else {
                StationRowsSkeleton()
            }
        } else if isQueryEmpty {
            if !starred.isEmpty {
                ListSectionHeader(title: "Favorites")
                rows(starred, section: "favorites")
                ListSectionHeader(title: "All stations").padding(.top, DS.Space.s)
            }
            rows(all, section: "all")
        } else if matches.isEmpty {
            StatusView.noStation(query).id(query)
        } else {
            rows(matches, section: "results")
        }
    }

    /// Starred stations also appear under "All stations"; the section prefix
    /// keeps every row id in the one LazyVStack unique.
    private func rows(_ results: [StationResult], section: String) -> some View {
        ForEach(results.map { (id: "\(section)-\($0.id)", result: $0) }, id: \.id) { entry in
            StationResultRow(result: entry.result) { onSelect(entry.result.stop) }
        }
    }

    private var field: some View {
        SearchQueryBar(query: $query) {
            TextField("Type a station", text: $query)
                .focused($focused)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .submitLabel(.search)
        }
    }
}

/// A station result: its name and the lines that stop there.
private struct StationResultRow: View {
    let result: StationResult
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: DS.Space.s) {
                Text(result.stop.stopName)
                    .font(.headline)
                    .foregroundStyle(.primary)
                    .lineLimit(1)
                if !result.lines.isEmpty {
                    FlowLayout(spacing: 6) {
                        ForEach(result.lines) { route in
                            ConnectingRouteChip(route: route) {}
                                .allowsHitTesting(false) // the row is the button
                        }
                    }
                }
            }
            .padding(.horizontal, DS.Space.card)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
    }
}

/// `StationResultRow`'s geometry in blocks, until the stop list loads.
private struct StationRowsSkeleton: View {
    var body: some View {
        SkeletonRows(count: 6) { index in
            VStack(alignment: .leading, spacing: DS.Space.s) {
                SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                SkeletonText(font: .caption, height: 14, width: index.isMultiple(of: 2) ? 96 : 140, cornerRadius: 7)
            }
            .padding(.horizontal, DS.Space.card)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
        }
    }
}
