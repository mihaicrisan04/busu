import SwiftUI

/// The picture on an item's page. Every id in `WHATS_NEW_GRAPHICS`;
/// `bun scripts/whats-new.ts --check` fails on a missing one.
enum WhatsNewGraphicKind: String {
    case homeScreen
    case lockScreen
    case station
    case timetable
    case stopsTimeline
    case mapType
    case stopLabel

    /// How much of the canvas's top a short frame may crop before its
    /// bottom: the timetable's map band and header margin, so its drum's
    /// resting row stays in view.
    var topSlack: CGFloat {
        self == .timetable ? 30 : 0
    }
}

/// An item's graphic, composed from the app's real views over a fixed sample,
/// on a 376 × 300 canvas scaled to the width it gets. A shorter frame (small
/// phones, large text) crops the canvas's bottom, past the kind's `topSlack`,
/// rather than shrinking it.
/// `beat` flips the sample's one number, once, while the item's tab fills.
/// Drawn at the default text size, like a picture. Decorative: never
/// hit-tested, never in the accessibility tree.
struct WhatsNewGraphic: View {
    let kind: WhatsNewGraphicKind?
    /// The item's stamp, for items from before 1.3, which have no graphic.
    let icon: String
    let beat: Bool

    static let canvas = CGSize(width: 376, height: 300)
    /// A map sheet's corners in a graphic.
    static let sheetRadius: CGFloat = 30

    var body: some View {
        GeometryReader { proxy in
            let scale = proxy.size.width / Self.canvas.width
            let overflow = scale > 0 ? Self.canvas.height - proxy.size.height / scale : 0
            art
                .frame(width: Self.canvas.width, height: Self.canvas.height)
                .dynamicTypeSize(.large)
                .offset(y: -min(max(overflow, 0), kind?.topSlack ?? 0))
                .scaleEffect(scale, anchor: .topLeading)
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
        case .timetable: TimetableSlice(beat: beat)
        case .stopsTimeline: StopsTimelineSlice(beat: beat)
        case .mapType: MapTypeSlice(beat: beat)
        case .stopLabel: StopLabelSlice(beat: beat)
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
