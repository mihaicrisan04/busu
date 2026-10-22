import SwiftUI

/// The selected bu/su icon, with native light and dark Composer renders.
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
