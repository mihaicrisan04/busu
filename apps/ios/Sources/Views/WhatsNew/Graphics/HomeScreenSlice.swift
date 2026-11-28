import SwiftUI

/// Item 1: a Home Screen at 9:41 with the station widget over the Busu icon
/// and a row of blank ones. The 25's minutes roll from 4 to 3 on the beat.
struct HomeScreenSlice: View {
    let beat: Bool

    @Environment(\.colorScheme) private var colorScheme

    private static let gridWidth: CGFloat = 330
    private static let icon: CGFloat = 62
    private static let iconRadius: CGFloat = 14

    var body: some View {
        ZStack(alignment: .topLeading) {
            PhoneWallpaper()
                .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height)
            StationWidgetPreview(station: WhatsNewSamples.station(beat: beat), width: Self.gridWidth)
                .widgetShadow()
                .offset(x: 23, y: 26)
            iconRow(withBusu: true)
                .offset(x: 23, y: 200)
            iconRow(withBusu: false)
                .offset(x: 23, y: 286)
        }
        .frame(width: WhatsNewGraphic.canvas.width, height: WhatsNewGraphic.canvas.height, alignment: .topLeading)
        .clipped()
    }

    private func iconRow(withBusu: Bool) -> some View {
        HStack(spacing: 0) {
            ForEach(0 ..< 4, id: \.self) { index in
                if index > 0 {
                    Spacer(minLength: 0)
                }
                if withBusu, index == 0 {
                    AppIconStore.shared.current.image
                        .resizable()
                        .frame(width: Self.icon, height: Self.icon)
                        .clipShape(.rect(cornerRadius: Self.iconRadius, style: .continuous))
                } else {
                    RoundedRectangle(cornerRadius: Self.iconRadius, style: .continuous)
                        .fill(.white.opacity(colorScheme == .dark ? 0.16 : 0.5))
                        .frame(width: Self.icon, height: Self.icon)
                }
            }
        }
        .frame(width: Self.gridWidth)
    }
}
