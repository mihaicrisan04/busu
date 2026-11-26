import SwiftUI
import WidgetKit

/// What Busu+ adds, one slide each.
enum PlusHeroSlide: Int, CaseIterable, Identifiable {
    case widgets, lockScreen, station, icons

    var id: Int {
        rawValue
    }

    var title: LocalizedStringKey {
        switch self {
        case .widgets: "Widgets"
        case .lockScreen: "Lock Screen"
        case .station: "Your station"
        case .icons: "App icons"
        }
    }

    var line: LocalizedStringKey {
        switch self {
        case .widgets: "Your next bus, on your Home Screen."
        case .lockScreen: "Follow your bus all the way to your stop."
        case .station: "Live minutes without opening the app."
        case .icons: "Make Busu yours."
        }
    }
}

/// The paywall's hero: the slides glide forward every few seconds, follow a
/// finger, wait while it's on them, and stay put with Reduce Motion.
///
/// Every page is built up front and its art drawn once into a bitmap, so a
/// glide only moves pictures. The strip ends in a copy of the opposite end;
/// landing on a copy hops, unseen, to its twin, so it goes round forever.
struct PlusHeroCarousel: View {
    /// The art is drawn on a 440 pt wide canvas and scaled to the screen.
    let scale: CGFloat
    let fold: PlusFold
    /// The slide it opens on.
    var opening: PlusHeroSlide = .widgets
    @State private var position = ScrollPosition()
    @State private var page = 1
    @State private var pageWidth: CGFloat = 0
    @State private var isTouched = false
    @State private var flatArt: [PlusHeroSlide: Image] = [:]
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.locale) private var locale
    @Environment(\.displayScale) private var displayScale
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    private static let dwell = Duration.seconds(7)
    private static let glide = Animation.smooth(duration: 0.7)
    private static let slides = PlusHeroSlide.allCases
    /// The last slide, the slides, the first slide.
    private static let strip = [slides[slides.count - 1]] + slides + [slides[0]]

    private var slide: PlusHeroSlide {
        Self.strip[page]
    }

    var body: some View {
        VStack(spacing: fold.dotsGap) {
            ScrollView(.horizontal) {
                HStack(alignment: .top, spacing: 0) {
                    ForEach(Self.strip.indices, id: \.self) { index in
                        let slide = Self.strip[index]
                        PlusHeroPage(slide: slide, art: flatArt[slide], scale: scale, fold: fold)
                            .containerRelativeFrame(.horizontal)
                            .accessibilityHidden(index == 0 || index == Self.strip.count - 1)
                    }
                }
                .scrollTargetLayout()
            }
            .scrollTargetBehavior(.paging)
            .scrollIndicators(.hidden)
            .scrollPosition($position)
            .onScrollGeometryChange(for: CGFloat.self) { $0.containerSize.width } action: { _, width in
                pageWidth = width
            }
            .onScrollGeometryChange(for: Int?.self) { geometry in
                let width = geometry.containerSize.width
                return width > 0 ? Int((geometry.contentOffset.x / width).rounded()) : nil
            } action: { _, current in
                if let current {
                    page = min(max(current, 0), Self.strip.count - 1)
                }
            }
            // opens on its slide, past the copy at the start
            .onAppear {
                page = opening.rawValue + 1
                position.scrollTo(id: page, anchor: .leading)
            }
            .onScrollPhaseChange { _, phase in
                isTouched = phase == .tracking || phase == .interacting || phase == .decelerating
                if phase == .idle {
                    hopOffCopy()
                }
            }
            dots
        }
        .task(id: isTouched) { await advance() }
        .task(id: FlatArtKey(scale: scale, colorScheme: colorScheme, locale: locale, dynamicTypeSize: dynamicTypeSize)) {
            await flatten()
        }
    }

    private var dots: some View {
        HStack(spacing: DS.Space.s) {
            ForEach(Self.slides) { dot in
                Circle()
                    .fill(.white.opacity(dot == slide ? 1 : 0.35))
                    .frame(width: 7, height: 7)
            }
        }
        .animation(DS.Motion.snappy, value: slide)
        .accessibilityHidden(true)
    }

    private func advance() async {
        guard !isTouched, !reduceMotion else { return }
        while !Task.isCancelled {
            try? await Task.sleep(for: Self.dwell)
            guard !Task.isCancelled, !isTouched, pageWidth > 0, page + 1 < Self.strip.count else { return }
            withAnimation(Self.glide) {
                position.scrollTo(x: CGFloat(page + 1) * pageWidth)
            }
        }
    }

    /// On a copy at either end, jumps to the twin it shows.
    private func hopOffCopy() {
        let twin = switch page {
        case 0: Self.strip.count - 2
        case Self.strip.count - 1: 1
        default: page
        }
        guard twin != page, pageWidth > 0 else { return }
        var unanimated = Transaction()
        unanimated.disablesAnimations = true
        withTransaction(unanimated) {
            position.scrollTo(x: CGFloat(twin) * pageWidth)
        }
    }

    /// Draws each slide's art once into a bitmap, so a glide moves pictures
    /// instead of redrawing the art's shadows, masks and clips on every frame.
    private func flatten() async {
        flatArt = [:]
        // after the paywall has slid up, one slide at a time
        try? await Task.sleep(for: .milliseconds(400))
        for slide in Self.slides {
            guard !Task.isCancelled else { return }
            let renderer = ImageRenderer(content: PlusHeroArt(slide: slide)
                .frame(width: PlusHeroArt.size.width, height: PlusHeroArt.size.height)
                .fontDesign(.rounded)
                .environment(\.colorScheme, colorScheme)
                .environment(\.locale, locale)
                .environment(\.dynamicTypeSize, dynamicTypeSize))
            renderer.scale = displayScale * scale
            flatArt[slide] = renderer.uiImage.map { Image(uiImage: $0) }
            try? await Task.sleep(for: .milliseconds(100))
        }
    }
}

/// One slide: the art, its title and its line.
private struct PlusHeroPage: View {
    let slide: PlusHeroSlide
    /// The art drawn flat, once it's ready.
    let art: Image?
    let scale: CGFloat
    let fold: PlusFold
    @ScaledMetric(relativeTo: .title) private var titleSize: CGFloat = 31
    @ScaledMetric(relativeTo: .body) private var lineSize: CGFloat = 17

    var body: some View {
        VStack(spacing: 0) {
            Group {
                if let art {
                    art.resizable()
                } else {
                    PlusHeroArt(slide: slide)
                        .frame(width: PlusHeroArt.size.width, height: PlusHeroArt.size.height)
                        .scaleEffect(scale, anchor: .top)
                }
            }
            .frame(width: PlusHeroArt.size.width * scale, height: PlusHeroArt.size.height * scale, alignment: .top)
            .accessibilityHidden(true)
            Text(slide.title)
                .font(.system(size: titleSize, weight: .black))
                .foregroundStyle(.white)
                .padding(.top, fold.titleGap)
                .padding(.horizontal, DS.Space.xl)
                .accessibilityAddTraits(.isHeader)
            Text(slide.line)
                .font(.system(size: lineSize, weight: .semibold))
                .foregroundStyle(.white.opacity(0.84))
                .frame(minHeight: 44, alignment: .top)
                .padding(.top, fold.lineGap)
                .padding(.horizontal, 40)
        }
        .multilineTextAlignment(.center)
    }
}

/// What the flat art depends on: drawn again when any of it changes.
private struct FlatArtKey: Equatable {
    let scale: CGFloat
    let colorScheme: ColorScheme
    let locale: Locale
    let dynamicTypeSize: DynamicTypeSize
}

// MARK: - Art

/// A slide's art on a 440 × 360 canvas, like Flighty's hero: a phone cut by
/// the top of the screen, with the real widget or Live Activity breaking out of
/// it at close to its real size.
struct PlusHeroArt: View {
    let slide: PlusHeroSlide
    @Environment(\.colorScheme) private var colorScheme

    static let size = CGSize(width: 440, height: 360)
    /// The widget, drawn at its size on a 440 pt phone, grows to this width.
    private static let popWidth: CGFloat = 384

    var body: some View {
        ZStack(alignment: .top) {
            switch slide {
            case .widgets:
                homeScreen { BoardView(entry: PlusHeroSamples.board, family: .systemMedium) }
            case .station:
                homeScreen {
                    StationColumnsBoard(
                        name: "Piața Mihai Viteazu",
                        rows: PlusHeroSamples.stationRows,
                        updatedAt: PlusHeroSamples.now,
                        fillsHeight: true
                    ) {
                        StationRefreshGlyph()
                    }
                }
            case .lockScreen:
                lockScreen
            case .icons:
                icons
            }
        }
        .frame(width: Self.size.width, height: Self.size.height, alignment: .top)
        .clipped()
    }

    private func homeScreen(@ViewBuilder widget: () -> some View) -> some View {
        ZStack(alignment: .top) {
            PlusHeroPhone { wallpaper(colorScheme) }
                .offset(y: -64)
                .frame(width: Self.size.width, height: Self.size.height, alignment: .top)
                .mask {
                    LinearGradient(
                        stops: [.init(color: .black, location: 0.64), .init(color: .clear, location: 0.96)],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                }
            widget()
                .padding(16)
                .frame(width: 364, height: 170)
                .background(Color(.secondarySystemGroupedBackground), in: .rect(cornerRadius: 22, style: .continuous))
                .scaleEffect(Self.popWidth / 364, anchor: .top)
                .shadow(color: .black.opacity(0.24), radius: 12, y: 12)
                .padding(.top, 150)
        }
    }

    private var lockScreen: some View {
        ZStack(alignment: .top) {
            PlusHeroPhone {
                ZStack(alignment: .bottom) {
                    wallpaper(.dark)
                    HStack {
                        lockButton("flashlight.off.fill")
                        Spacer()
                        lockButton("camera.fill")
                    }
                    .padding(.horizontal, 38)
                    .padding(.bottom, 52)
                    Capsule()
                        .fill(.white)
                        .frame(width: 140, height: 5)
                        .padding(.bottom, 9)
                }
            }
            .offset(y: Self.size.height - PhoneMetrics.height)
            FollowLockScreen(
                attributes: PlusHeroSamples.follow,
                state: PlusHeroSamples.followState,
                isStale: false
            )
            .frame(width: 408)
            .background(PlusHeroSamples.activityFill)
            .clipShape(.rect(cornerRadius: 24, style: .continuous))
            .shadow(color: .black.opacity(0.24), radius: 12, y: 12)
            .padding(.top, 150)
        }
    }

    private var icons: some View {
        ZStack(alignment: .topLeading) {
            icon(.dark, left: 6, top: 176, turn: -8)
            icon(.green, left: 314, top: 176, turn: 8)
            icon(.purple, left: 110, top: 142, turn: -3)
            icon(.gold, left: 210, top: 142, turn: 3)
        }
        .frame(width: Self.size.width, height: Self.size.height, alignment: .topLeading)
    }

    private func icon(_ icon: AppIcon, left: CGFloat, top: CGFloat, turn: Double) -> some View {
        icon.image
            .resizable()
            .frame(width: 120, height: 120)
            .shadow(color: .black.opacity(0.22), radius: 7, y: 6)
            .rotationEffect(.degrees(turn))
            .offset(x: left, y: top)
    }

    private func wallpaper(_ scheme: ColorScheme) -> some View {
        Image(decorative: scheme == .dark ? "PlusWallpaperDark" : "PlusWallpaperLight")
            .resizable()
            .scaledToFill()
    }

    private func lockButton(_ symbol: String) -> some View {
        Image(systemName: symbol)
            .font(.system(size: 20, weight: .semibold))
            .foregroundStyle(.white)
            .frame(width: 54, height: 54)
            .background(.black.opacity(0.32), in: .circle)
    }
}

/// A phone 344 pt wide, its screen drawn at a 440 pt phone's size and scaled down.
struct PlusHeroPhone<Screen: View>: View {
    @ViewBuilder let screen: Screen

    var body: some View {
        screen
            .frame(width: 440, height: 956)
            .scaleEffect(PhoneMetrics.screenScale, anchor: .topLeading)
            .frame(
                width: 440 * PhoneMetrics.screenScale, height: 956 * PhoneMetrics.screenScale, alignment: .topLeading
            )
            .clipShape(.rect(cornerRadius: PhoneMetrics.width * 0.14, style: .continuous))
            .padding(PhoneMetrics.bezel)
            .background(Color(hex: "0D0D10"), in: .rect(cornerRadius: PhoneMetrics.width * 0.161, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: PhoneMetrics.width * 0.161, style: .continuous)
                    .strokeBorder(Color(hex: "3B3B42"), lineWidth: 1.5)
            }
            .environment(\.colorScheme, .dark)
    }
}

private enum PhoneMetrics {
    static let width: CGFloat = 344
    static let bezel = width * 0.021
    static let screenScale = (width - 2 * bezel) / 440
    static let height = 956 * screenScale + 2 * bezel
}

/// The hero's sample data, shaped like the mockups: 09:41 on lines 25 and 35,
/// Piața Mihai Viteazu's board, and the 25 four minutes out.
enum PlusHeroSamples {
    static var now: Date {
        Calendar.current.date(bySettingHour: 9, minute: 41, second: 0, of: .now) ?? .now
    }

    static var board: BoardEntry {
        func terminal(_ name: String, first: Int, every: Int) -> WidgetTimetable.Terminal {
            let times = stride(from: first, to: 11 * 60, by: every)
                .map { String(format: "%02d:%02d", $0 / 60, $0 % 60) }
            let days = Dictionary(uniqueKeysWithValues: ServiceDay.allCases.map { ($0.rawValue, times) })
            return .init(name: name, departures: days)
        }
        let nineish = 9 * 60 + 28
        let sources = [
            BoardSource(line: "25", terminals: [
                terminal("Clăbucet", first: nineish + 1, every: 5), terminal("Snagov Nord", first: nineish, every: 6)
            ]),
            BoardSource(line: "35", terminals: [
                terminal("Zorilor", first: nineish, every: 6), terminal("P-ța Gării Sud", first: nineish, every: 6)
            ])
        ]
        return BoardEntry(sources: sources, at: now, family: .systemMedium)
    }

    static var stationRows: [StationCountdown.Row] {
        [
            .init(line: "35", routeType: 3, when: .minutes(4)),
            .init(line: "9", routeType: 3, when: .scheduled(now.addingTimeInterval(7 * 60), exact: false)),
            .init(line: "4", routeType: 3, when: .scheduled(now.addingTimeInterval(11 * 60), exact: false))
        ]
    }

    static let follow = FollowAttributes(
        line: "25", routeType: 3, tone: .purple, headsign: "Snagov Nord", stopId: 0,
        stopName: "Piața Mihai Viteazu", vehicleId: "0", startedAt: .now
    )

    static var followState: FollowAttributes.ContentState {
        .init(arrivesAt: UnixTime(.now.addingTimeInterval(4 * 60 + 20)), atStation: false, updatedAt: UnixTime(.now))
    }

    /// The lock screen's banner glass, tinted like the system's. A tint without
    /// the blur: the wallpaper behind it is a soft gradient, and the hero
    /// flattens its art into a bitmap, which can't hold a material.
    static let activityFill = Color(UIColor {
        $0.userInterfaceStyle == .dark
            ? UIColor(red: 28 / 255, green: 28 / 255, blue: 30 / 255, alpha: 0.72)
            : UIColor(white: 1, alpha: 0.78)
    })
}
