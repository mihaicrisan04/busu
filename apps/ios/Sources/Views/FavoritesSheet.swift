import SwiftUI

struct FavoritesSheet: View {
    @EnvironmentObject private var favorites: FavoritesManager
    let onShowAllRoutes: () -> Void
    let onRouteTap: (FavoriteRoute) -> Void

    var body: some View {
        VStack(spacing: 0) {
            handle
            header
            if favorites.favorites.isEmpty {
                emptyState
            } else {
                favoritesList
            }
            Spacer()
        }
    }

    private var handle: some View {
        Capsule()
            .fill(Color(.systemGray4))
            .frame(width: 36, height: 5)
            .padding(.top, 8)
    }

    private var header: some View {
        HStack {
            Text("Favorites")
                .font(.headline)
            Spacer()
            Button(action: onShowAllRoutes) {
                HStack(spacing: 4) {
                    Text("All Routes")
                        .font(.subheadline)
                    Image(systemName: "chevron.right")
                        .font(.caption)
                }
                .foregroundColor(.blue)
            }
        }
        .padding()
    }

    private var emptyState: some View {
        VStack(spacing: 12) {
            Image(systemName: "star")
                .font(.system(size: 40))
                .foregroundColor(.gray)
            Text("No favorites yet")
                .foregroundColor(.secondary)
            Button(action: onShowAllRoutes) {
                Text("Browse all routes")
                    .font(.subheadline)
                    .foregroundColor(.blue)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 32)
    }

    private var favoritesList: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 12) {
                ForEach(favorites.favorites, id: \.routeId) { favorite in
                    FavoriteCard(favorite: favorite) {
                        onRouteTap(favorite)
                    }
                }
            }
            .padding(.horizontal)
        }
    }
}

struct FavoriteCard: View {
    let favorite: FavoriteRoute
    let onTap: () -> Void

    var body: some View {
        Button(action: onTap) {
            VStack(spacing: 6) {
                Text(favorite.shortName)
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(.white)
                    .frame(width: 50, height: 50)
                    .background(favorite.color)
                    .cornerRadius(10)

                Text(favorite.shortName)
                    .font(.caption2)
                    .foregroundColor(.secondary)
                    .lineLimit(1)
                    .frame(width: 60)
            }
        }
    }
}
