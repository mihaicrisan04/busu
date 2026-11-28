import SwiftUI

/// The picture on an item's page. Every id in `WHATS_NEW_GRAPHICS`;
/// `bun scripts/whats-new.ts --check` fails on a missing one.
enum WhatsNewGraphicKind: String {
    case homeScreen
    case lockScreen
    case station
}

/// An item's graphic, composed from the app's real views over a fixed sample,
/// on a 376 × 300 canvas scaled to the width it gets. A shorter frame (small
/// phones, large text) crops the canvas's bottom rather than shrinking it.
/// `beat` flips the sample's one number, once, while the item's tab fills.
/// Decorative: never hit-tested, never in the accessibility tree.
struct WhatsNewGraphic: View {
    let kind: WhatsNewGraphicKind?
    /// The item's stamp, for items from before 1.3, which have no graphic.
    let icon: String
    let beat: Bool

    static let canvas = CGSize(width: 376, height: 300)

    var body: some View {
        GeometryReader { proxy in
            art
                .frame(width: Self.canvas.width, height: Self.canvas.height)
                .scaleEffect(proxy.size.width / Self.canvas.width, anchor: .topLeading)
        }
        .clipShape(.rect(cornerRadius: DS.Radii.cardFrame, style: .continuous))
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    @ViewBuilder
    private var art: some View {
        switch kind {
        case .homeScreen: HomeScreenSlice(beat: beat)
        case .lockScreen: LockScreenSlice(beat: beat)
        case .station: StationSlice(beat: beat)
        case nil:
            WhatsNewItemIcon(icon: icon, size: 72)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(Color.cardInterior)
        }
    }
}

/// The wallpaper behind every in-app Home and Lock Screen graphic: the
/// paywall's, so no system wallpaper ships with the app. Follows the colour
/// scheme; the Lock Screen always wears the dark one.
struct PhoneWallpaper: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        Image(decorative: colorScheme == .dark ? "PlusWallpaperDark" : "PlusWallpaperLight")
            .resizable()
            .scaledToFill()
    }
}

/// An older item's glyph, stamped in the brand tone.
struct WhatsNewItemIcon: View {
    let icon: String
    var size: CGFloat = 30

    var body: some View {
        Stamp(tone: .purple) {
            Image(systemName: Self.symbols[icon] ?? "sparkles")
                .font(.system(size: size, weight: .semibold))
        }
        .accessibilityHidden(true)
    }

    /// Every id in `WHATS_NEW_ICONS`; `bun scripts/whats-new.ts --check` fails on a missing one.
    static let symbols = [
        "locate": "location.fill",
        "stop": "mappin.and.ellipse",
        "favorite": "star.fill",
        "night": "moon.zzz.fill",
        "language": "globe",
        "timetable": "calendar",
        "map": "map.fill",
        "bus": "bus.fill",
        "notification": "bell.fill",
        "widget": "square.grid.2x2.fill",
        "ticket": "ticket.fill",
        "offline": "wifi.slash",
        "search": "magnifyingglass",
        "settings": "gearshape.fill",
        "new": "sparkles"
    ]
}
