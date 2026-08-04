import SwiftUI

/// The selected F brand icon for in-app identity placements. The asset catalog
/// supplies light and dark artwork; iOS applies its own mask to the app icon,
/// while these in-app placements use the matching design-system radius.
struct BusuIcon: View {
    let size: CGFloat
    var cornerRadius: CGFloat = DS.Radii.cardFrame

    var body: some View {
        Image(decorative: "BusuIcon")
            .resizable()
            .interpolation(.high)
            .scaledToFit()
            .frame(width: size, height: size)
            .compositingGroup()
            .clipShape(.rect(cornerRadius: cornerRadius, style: .continuous))
    }
}

#Preview {
    HStack(spacing: DS.Space.xl) {
        BusuIcon(size: 118)
        BusuIcon(size: 54, cornerRadius: DS.Radii.badge)
    }
    .padding()
}
