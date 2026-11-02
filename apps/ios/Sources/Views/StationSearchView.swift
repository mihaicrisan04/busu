import SwiftUI

/// Search's Stations mode: a name field on the system keyboard and the
/// matching stations, each with the lines that stop there. Picking one opens
/// its arrivals sheet.
struct StationSearchView: View {
    let onSelect: (PlainStop) -> Void

    @EnvironmentObject private var repository: TransitDataRepository
    @State private var query = ""
    /// Lines per stop for every station, fetched in one batch the repository caches.
    @State private var lines: [Int: [ConnectingRoute]] = [:]
    @FocusState private var focused: Bool
    /// A new query starts the list again from the top.
    @State private var position = ScrollPosition(edge: .top)

    private var results: [StationResult] {
        StationMatching.results(StationMatching.filter(repository.allStops, query: query), lines: lines)
    }

    var body: some View {
        VStack(spacing: 0) {
            field
            ScrollView {
                LazyVStack(spacing: DS.Space.s) { content }
                    .padding(.horizontal)
                    .padding(.vertical, DS.Space.s)
                    .animation(Skeleton.crossfade, value: repository.allStops.isEmpty)
            }
            .scrollDismissesKeyboard(.immediately)
            .scrollPosition($position)
        }
        .onChange(of: query) { position.scrollTo(edge: .top) }
        .task(id: repository.allStops.count) {
            guard !repository.allStops.isEmpty else { return }
            lines = await repository.fetchStopRoutes(stopIds: repository.allStops.map(\.stopId)) ?? lines
        }
        .onAppear { focused = true }
        .sensoryFeedback(.selection, trigger: query)
    }

    @ViewBuilder
    private var content: some View {
        if repository.allStops.isEmpty {
            if repository.isOffline {
                StatusView.offline { Task { await repository.recover() } }
            } else {
                StationRowsSkeleton()
            }
        } else if query.trimmingCharacters(in: .whitespaces).isEmpty {
            EmptyView()
        } else if results.isEmpty {
            StatusView.noStation(query).id(query)
        } else {
            ForEach(results) { result in
                StationResultRow(result: result) { onSelect(result.stop) }
            }
        }
    }

    private var field: some View {
        HStack(spacing: DS.Space.s) {
            TextField("Search stations", text: $query)
                .font(.title3.weight(.semibold))
                .focused($focused)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .submitLabel(.search)
            if !query.isEmpty {
                Button { query = "" } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.title3)
                        .foregroundStyle(.secondary)
                }
                .accessibilityLabel("Clear")
            }
        }
        .padding(.horizontal, DS.Space.card)
        .frame(height: 48)
        .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
        .padding(.horizontal)
        .padding(.top, DS.Space.s)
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
