import SwiftUI

/// Default sheet state: a search-styled button (opens the routes list), a
/// settings gear, and the favorites carousel. Sized to fit the collapsed peek
/// detent.
struct HomeSheet: View {
    @EnvironmentObject private var favorites: FavoritesManager
    let onSearch: () -> Void
    let onRouteTap: (FavoriteRoute) -> Void

    var body: some View {
        VStack(spacing: 16) {
            searchButton
            favoritesSection
            Spacer(minLength: 0)
        }
        .padding(.top, 20)
    }

    private var searchButton: some View {
        Button(action: onSearch) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                Text("Search for a line")
                Spacer(minLength: 0)
            }
            .font(.body)
            .fontDesign(.default)
            .foregroundStyle(.secondary)
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
            .background(Color(.systemGray6), in: Capsule())
        }
        .buttonStyle(.plain)
        .padding(.horizontal)
        .accessibilityLabel("Search for a line")
    }

    @ViewBuilder
    private var favoritesSection: some View {
        if favorites.favorites.isEmpty {
            emptyState
        } else {
            VStack(alignment: .leading, spacing: 10) {
                Text("Favorites")
                    .font(.headline)
                    .padding(.horizontal)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 12) {
                        ForEach(favorites.favorites, id: \.routeId) { favorite in
                            FavoriteCard(favorite: favorite) { onRouteTap(favorite) }
                        }
                    }
                    .padding(.horizontal)
                }
            }
        }
    }

    private var emptyState: some View {
        VStack(spacing: 10) {
            Image(systemName: "star")
                .font(.title)
                .foregroundStyle(.secondary)
            Text("No favorites yet")
                .font(.subheadline)
                .foregroundStyle(.secondary)
            Button("Browse all lines", action: onSearch)
                .font(.subheadline)
        }
        .frame(maxWidth: .infinity)
        .padding(.top, 8)
    }
}

struct FavoriteCard: View {
    let favorite: FavoriteRoute
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            VStack(spacing: 6) {
                Text(favorite.shortName)
                    .font(.system(size: 18, weight: .bold, design: .rounded))
                    .foregroundStyle(.white)
                    .frame(width: 56, height: 56)
                    .background(favorite.color, in: .rect(cornerRadius: 14))
                Image(systemName: favorite.typeIcon)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Line \(favorite.shortName)")
    }
}
