import SwiftUI

/// The bu/su icon as the store shows it: always the default render, whatever
/// the system appearance.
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
