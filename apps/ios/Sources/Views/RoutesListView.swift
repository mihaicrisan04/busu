import SwiftUI

struct RoutesListView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @EnvironmentObject private var favorites: FavoritesManager
    @StateObject private var vm = RoutesViewModel()
    @Environment(\.dismiss) private var dismiss

    private let columns = [
        GridItem(.flexible()),
        GridItem(.flexible())
    ]

    var body: some View {
        VStack(spacing: 0) {
            filterBar
            searchBar
            routesGrid
        }
        .navigationTitle("Cluj-Napoca")
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("Done") { dismiss() }
            }
        }
        .task { vm.bind(to: repository) }
        .onChange(of: vm.searchText) { vm.applyFilter() }
    }

    private var filterBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                FilterChip(title: "All", icon: "list.bullet", isSelected: vm.selectedType == nil) {
                    vm.setTypeFilter(nil)
                }
                FilterChip(title: "Bus", icon: "bus.fill", isSelected: vm.selectedType == 3) {
                    vm.setTypeFilter(3)
                }
                FilterChip(title: "Tram", icon: "tram.fill", isSelected: vm.selectedType == 0) {
                    vm.setTypeFilter(0)
                }
                FilterChip(title: "Trolley", icon: "bus.fill", isSelected: vm.selectedType == 11) {
                    vm.setTypeFilter(11)
                }
            }
            .padding(.horizontal)
            .padding(.vertical, 8)
        }
    }

    private var searchBar: some View {
        HStack {
            Image(systemName: "magnifyingglass")
                .foregroundColor(.secondary)
            TextField("Search for a bus line", text: $vm.searchText)
        }
        .padding(10)
        .background(Color(.systemGray6))
        .cornerRadius(10)
        .padding(.horizontal)
        .padding(.bottom, 8)
    }

    private var routesGrid: some View {
        ScrollView {
            LazyVGrid(columns: columns, spacing: 12) {
                ForEach(vm.filteredRoutes, id: \.routeId) { route in
                    RouteCard(route: route, isFavorite: favorites.isFavorite(routeId: route.routeId)) {
                        favorites.toggleFavorite(from: route)
                    }
                }
            }
            .padding()
        }
    }
}

struct FilterChip: View {
    let title: String
    let icon: String
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.caption)
                Text(title)
                    .font(.subheadline)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(isSelected ? Color.blue : Color(.systemGray6))
            .foregroundColor(isSelected ? .white : .primary)
            .cornerRadius(20)
        }
    }
}

struct RouteCard: View {
    let route: LocalRoute
    let isFavorite: Bool
    let onFavoriteTap: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(route.shortName)
                    .font(.system(size: 24, weight: .bold))
                    .foregroundColor(.white)
                    .frame(width: 48, height: 48)
                    .background(route.color)
                    .cornerRadius(10)

                Spacer()

                Button(action: onFavoriteTap) {
                    Image(systemName: isFavorite ? "star.fill" : "star")
                        .foregroundColor(isFavorite ? .yellow : .gray)
                }
            }

            Text(route.longName)
                .font(.caption)
                .foregroundColor(.secondary)
                .lineLimit(2)
        }
        .padding()
        .background(Color(.systemBackground))
        .cornerRadius(12)
        .shadow(color: .black.opacity(0.05), radius: 2, y: 1)
    }
}
