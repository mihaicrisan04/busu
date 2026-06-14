import SwiftUI

/// Schedules tab — a Transit-style list of every line with its next scheduled
/// departure per direction (swipe a row to flip direction). Favourites sit in
/// their own section on top, then all other lines. Tapping a line opens its full
/// detail + timetable in a full-screen cover, reusing the map's `RouteSheet`.
/// A tapped line + the direction the row was showing, so the detail opens on the
/// matching page.
private struct LineEntry: Identifiable {
    let selection: RouteSelection
    let direction: Int
    var id: Int {
        selection.routeId
    }
}

struct SchedulesView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var vm = SchedulesViewModel()

    @State private var selected: LineEntry?

    var body: some View {
        NavigationStack {
            Group {
                if repository.routes.isEmpty {
                    ContentUnavailableView("Loading lines…", systemImage: "clock")
                } else {
                    list
                }
            }
            .navigationTitle("Schedules")
        }
        .fullScreenCover(item: $selected) { entry in
            LineDetailView(selection: entry.selection, initialDirection: entry.direction) { selected = nil }
        }
        .task { vm.bind(repository: repository) }
        .sensoryFeedback(.selection, trigger: selected?.id)
    }

    private var list: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                if !favoriteRoutes.isEmpty {
                    header("Favorites")
                    rows(favoriteRoutes)
                    header("All lines")
                }
                rows(otherRoutes)
            }
        }
    }

    private func rows(_ routes: [LocalRoute]) -> some View {
        ForEach(routes, id: \.routeId) { route in
            ScheduleRouteRow(
                route: route,
                summary: vm.summaries[route.routeId],
                isLoaded: vm.isLoaded(route.routeId),
                onSelect: { direction in
                    selected = LineEntry(selection: RouteSelection(route: route), direction: direction)
                }
            )
            .task { await vm.load(route: route) }
            Divider()
        }
    }

    private func header(_ title: String) -> some View {
        Text(title)
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal)
            .padding(.top, DS.Space.l)
            .padding(.bottom, DS.Space.s)
    }

    private var favoriteRoutes: [LocalRoute] {
        let favIds = Set(favorites.favorites.map(\.routeId))
        return repository.routes
            .filter { favIds.contains($0.routeId) }
            .sorted { $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending }
    }

    private var otherRoutes: [LocalRoute] {
        let favIds = Set(favorites.favorites.map(\.routeId))
        return repository.routes
            .filter { !favIds.contains($0.routeId) }
            .sorted { $0.shortName.localizedStandardCompare($1.shortName) == .orderedAscending }
    }
}
