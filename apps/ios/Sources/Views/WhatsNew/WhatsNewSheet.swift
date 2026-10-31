import SwiftUI

/// After an update: the stamped hero, what changed in a few rows, one flat CTA
/// and a link to the full changelog. A plain sheet, swiped away like any other
/// (BUSU-25). Debug builds carry a slider button that opens the tuning panel
/// over the bottom half, so knobs move the sheet live.
struct WhatsNewSheet: View {
    let content: WhatsNewContent

    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var revealed = false
    #if DEBUG
        @State private var showsTuning = false
    #endif

    var body: some View {
        let tuning = WhatsNewTuning.current
        ScrollView {
            VStack(spacing: DS.Space.xl) {
                VStack(spacing: DS.Space.l) {
                    WhatsNewHero(id: content.hero, version: content.version, tuning: tuning)
                    header
                }
                .modifier(Reveal(isShown: shows(tuning), delay: 0, reduceMotion: reduceMotion))
                VStack(alignment: .leading, spacing: DS.Space.xl) {
                    ForEach(Array(content.items.enumerated()), id: \.offset) { index, item in
                        row(item, tuning: tuning)
                            .modifier(Reveal(
                                isShown: shows(tuning),
                                delay: tuning.stagger * Double(index + 1),
                                reduceMotion: reduceMotion
                            ))
                    }
                }
            }
            .padding(.horizontal, DS.Space.xl)
            .padding(.top, DS.Space.xl + DS.Space.l)
            .padding(.bottom, DS.Space.l)
        }
        .scrollBounceBehavior(.basedOnSize)
        .safeAreaInset(edge: .bottom) { actions }
        .background(Color(.systemGroupedBackground))
        .presentationDetents([.large])
        .presentationDragIndicator(.visible)
        .presentationBackground(Color(.systemGroupedBackground))
        .onAppear { revealed = true }
        #if DEBUG
            .overlay(alignment: .topTrailing) { tuningButton }
        #endif
    }

    private func shows(_ tuning: WhatsNewTuning) -> Bool {
        revealed || !tuning.reveal
    }

    private var header: some View {
        VStack(spacing: DS.Space.xs) {
            Text("What’s new in Busu")
                .font(.title.bold())
                .accessibilityAddTraits(.isHeader)
            Text("Version \(SemanticVersion(content.version)?.short ?? content.version)")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.secondary)
        }
        .multilineTextAlignment(.center)
    }

    private func row(_ item: WhatsNewFeed.Item, tuning: WhatsNewTuning) -> some View {
        HStack(spacing: DS.Space.l) {
            WhatsNewItemIcon(icon: item.icon, tuning: tuning)
                .frame(width: 44)
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: item.title.text)
                    .font(.headline)
                Text(verbatim: item.body.text)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
        }
        .accessibilityElement(children: .combine)
    }

    private var actions: some View {
        VStack(spacing: DS.Space.m) {
            Button("Continue") { dismiss() }
                .buttonStyle(PrimaryButtonStyle())
            Button("All changes") {
                Telemetry.track(.whatsNewChangelogOpened(version: content.version))
                openURL(AppLinks.changelog)
            }
            .font(.body.weight(.semibold))
            .tint(Color.forRouteType(11))
            .accessibilityHint("Opens in browser")
        }
        .padding(.horizontal, DS.Space.xl)
        .padding(.top, DS.Space.m)
        .padding(.bottom, DS.Space.s)
        .background(Color(.systemGroupedBackground))
    }

    #if DEBUG
        private var tuningButton: some View {
            Button {
                showsTuning = true
            } label: {
                Image(systemName: "slider.horizontal.3")
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.circle)
            .tint(.secondary)
            .padding(DS.Space.l)
            .accessibilityLabel(Text(verbatim: "Tune"))
            .sheet(isPresented: $showsTuning) {
                NavigationStack {
                    List { WhatsNewTuningSections() }
                        .navigationTitle(Text(verbatim: "Tune What’s New"))
                        .navigationBarTitleDisplayMode(.inline)
                }
                .presentationDetents([.height(320), .medium, .large])
                .presentationBackgroundInteraction(.enabled(upThrough: .medium))
            }
        }
    #endif
}

/// A row's glyph, stamped like the hero: an SF Symbol, or the signage art when
/// the tuning asks for it and the item has some.
struct WhatsNewItemIcon: View {
    let icon: String
    let tuning: WhatsNewTuning

    var body: some View {
        Stamp(tone: tuning.tone) {
            if tuning.icons == .art, let art = Self.art[icon] {
                art.image
                    .renderingMode(.template)
                    .resizable()
                    .scaledToFit()
                    .frame(width: tuning.iconSize * 1.3, height: tuning.iconSize * 1.3)
            } else {
                Image(systemName: Self.symbols[icon] ?? "sparkles")
                    .font(.system(size: tuning.iconSize, weight: .semibold))
            }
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

    private static let art: [String: StatusIllustration] = [
        "stop": .noArrivals,
        "favorite": .noFavorites,
        "night": .asleep,
        "timetable": .noTimetable,
        "offline": .offline,
        "search": .noMatch,
        "bus": .friday
    ]
}

/// Fades and lifts a block in after `delay`; plain fade with Reduce Motion.
private struct Reveal: ViewModifier {
    let isShown: Bool
    let delay: Double
    let reduceMotion: Bool

    func body(content: Content) -> some View {
        content
            .opacity(isShown ? 1 : 0)
            .offset(y: isShown || reduceMotion ? 0 : 8)
            .animation(.snappy(duration: 0.35).delay(delay), value: isShown)
    }
}

#if DEBUG
    #Preview {
        Color.clear.sheet(isPresented: .constant(true)) {
            WhatsNewSheet(content: WhatsNewContent(
                version: "1.2.0",
                hero: nil,
                items: WhatsNewFeed.demo(.four)?.releases.first?.items ?? []
            ))
        }
    }
#endif
