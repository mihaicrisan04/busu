import SwiftUI
import WidgetKit

/// Settings → Widgets, a grouped list like the rest of Settings: a gallery of
/// every widget drawn with your own favourites, the Lock Screen, the timetables
/// the widgets read offline, and how to add one.
struct WidgetSettingsView: View {
    @EnvironmentObject private var repository: TransitDataRepository
    @State private var timetable = WidgetTimetableStore.load()
    @State private var refreshing = false
    @State private var failed = false
    @State private var page: WidgetPreview.Kind?
    @State private var galleryWidth: CGFloat = 0

    var body: some View {
        List {
            gallerySection
            lockScreenSection
            timetablesSection
            stepsSection
        }
        .listStyle(.grouped)
        .scrollContentBackground(.hidden)
        .toolbarTopFade()
        .background(Color(.systemGroupedBackground))
        .navigationTitle("Widgets")
        .navigationBarTitleDisplayMode(.inline)
    }

    /// The native widget-gallery carousel: one widget centred, its neighbours
    /// peeking in smaller and faded, snapping one at a time.
    private var gallerySection: some View {
        Section {
            VStack(spacing: DS.Space.m) {
                ScrollView(.horizontal, showsIndicators: false) {
                    LazyHStack(spacing: DS.Space.m) {
                        ForEach(WidgetPreview.Kind.allCases) { kind in
                            WidgetPreview(kind: kind, timetable: timetable)
                                .scrollTransition(axis: .horizontal) { content, phase in
                                    content
                                        .scaleEffect(phase.isIdentity ? 1 : 0.88)
                                        .opacity(phase.isIdentity ? 1 : 0.5)
                                }
                        }
                    }
                    .scrollTargetLayout()
                }
                .contentMargins(.horizontal, max((galleryWidth - WidgetPreview.pageWidth) / 2, 0), for: .scrollContent)
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { galleryWidth = $0 }
                .scrollTargetBehavior(.viewAligned)
                .scrollPosition(id: $page)
                .sensoryFeedback(.selection, trigger: page)
                .scrollClipDisabled()
                PageDots(count: WidgetPreview.Kind.allCases.count, current: currentPage)
                Text("Shows your newest favourites until you pick a line.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, DS.Space.l)
            }
            .padding(.vertical, DS.Space.m)
            .listRowInsets(EdgeInsets())
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
        }
        .listSectionSeparator(.hidden)
    }

    private var currentPage: Int {
        WidgetPreview.Kind.allCases.firstIndex(of: page ?? .line) ?? 0
    }

    private var lockScreenSection: some View {
        Section {
            HStack(spacing: DS.Space.m) {
                BoardView(entry: preview(shape: [1], family: .accessoryRectangular), family: .accessoryRectangular)
                    .frame(width: 150, height: 64)
                    .background(Color(.tertiarySystemGroupedBackground), in: .rect(cornerRadius: DS.Radii.card))
                    .environment(\.colorScheme, .dark)
                Text("Customise the Lock Screen, tap the widget area, then add Busu.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            .padding(.vertical, DS.Space.xs)
            .settingsRow()
        } header: {
            Text("Lock Screen")
        }
    }

    private var timetablesSection: some View {
        Section {
            if let timetable {
                LabeledContent {
                    Text(timetable.lines.count, format: .number)
                } label: {
                    SettingsRowLabel(icon: "tablecells.fill", title: "Saved lines")
                }
                .settingsRow()
                LabeledContent {
                    Text(timetable.updatedAt.formatted(.relative(presentation: .named)))
                } label: {
                    SettingsRowLabel(icon: "clock.fill", title: "Updated")
                }
                .settingsRow()
            } else {
                SettingsRowLabel(
                    icon: "icloud.and.arrow.down.fill", title: "Not saved yet",
                    subtitle: "Busu saves them the next time it opens with internet."
                )
                .settingsRow()
            }
            Button {
                Task { await refresh() }
            } label: {
                HStack {
                    SettingsRowLabel(
                        icon: "arrow.clockwise", title: "Update now",
                        subtitle: failed ? "Couldn't update. Check your connection and try again." : nil
                    )
                    Spacer()
                    if refreshing {
                        ProgressView()
                    }
                }
                .contentShape(.rect)
            }
            .disabled(refreshing)
            .settingsRow()
        } header: {
            Text("Timetables")
        }
    }

    private var stepsSection: some View {
        Section {
            SettingsRowLabel(icon: "1.circle.fill", title: "Touch and hold an empty spot on the Home Screen.")
                .settingsRow()
            SettingsRowLabel(icon: "2.circle.fill", title: "Tap Edit, then Add Widget, and search for Busu.")
                .settingsRow()
            SettingsRowLabel(
                icon: "3.circle.fill", title: "To change the line, touch and hold the widget, then Edit Widget."
            )
            .settingsRow()
        } header: {
            Text("Add a widget")
        }
    }

    private func preview(shape: [Int], family: WidgetFamily) -> BoardEntry {
        BoardEntry(sources: WidgetPreview.sources(shape: shape, timetable: timetable), at: Date(), family: family)
    }

    private func refresh() async {
        refreshing = true
        failed = !(await WidgetTimetableSync.refresh(using: repository, force: true))
        timetable = WidgetTimetableStore.load()
        refreshing = false
    }
}

/// One widget kind on a widget card, scaled down to fit the carousel page.
private struct WidgetPreview: View {
    enum Kind: CaseIterable, Identifiable {
        case line, bothTerminals, twoLines, fourLines

        var id: Self {
            self
        }

        var title: LocalizedStringKey {
            switch self {
            case .line: "Line"
            case .bothTerminals: "Both terminals"
            case .twoLines: "Two lines"
            case .fourLines: "Four lines"
            }
        }

        var sizes: LocalizedStringKey {
            switch self {
            case .line: "Small · Lock Screen"
            case .bothTerminals, .twoLines: "Medium · Large"
            case .fourLines: "Large"
            }
        }

        var family: WidgetFamily {
            switch self {
            case .line: .systemSmall
            case .bothTerminals, .twoLines: .systemMedium
            case .fourLines: .systemLarge
            }
        }

        /// The widget's size on a 6.1" iPhone, in points.
        var size: CGSize {
            switch family {
            case .systemSmall: CGSize(width: 158, height: 158)
            case .systemMedium: CGSize(width: 338, height: 158)
            default: CGSize(width: 338, height: 354)
            }
        }

        /// Terminals per line.
        var shape: [Int] {
            switch self {
            case .line: [1]
            case .bothTerminals: [2]
            case .twoLines: [2, 2]
            case .fourLines: [2, 2, 2, 2]
            }
        }
    }

    let kind: Kind
    let timetable: WidgetTimetable?

    /// Narrow enough that both neighbours peek in, wide enough to read a medium widget.
    static let pageWidth: CGFloat = 236
    /// Every preview sits in the same box so the titles line up across pages.
    private static let boxHeight: CGFloat = 180

    var body: some View {
        let size = kind.size
        let scale = min(1, Self.pageWidth / size.width, Self.boxHeight / size.height)
        VStack(spacing: DS.Space.m) {
            board
                .frame(width: size.width, height: size.height)
                .scaleEffect(scale)
                .frame(width: Self.pageWidth, height: Self.boxHeight)
            VStack(spacing: 2) {
                Text(kind.title)
                    .font(.subheadline.weight(.bold))
                Text(kind.sizes)
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
        .frame(width: Self.pageWidth)
    }

    private var board: some View {
        let entry = BoardEntry(
            sources: Self.sources(shape: kind.shape, timetable: timetable), at: Date(), family: kind.family
        )
        return BoardView(entry: entry, family: kind.family)
            .padding(DS.Space.l)
            .background {
                RoundedRectangle(cornerRadius: 22)
                    .fill(Color(.secondarySystemGroupedBackground))
                    .shadow(color: .black.opacity(0.12), radius: 16, y: 8)
            }
            .accessibilityHidden(true)
    }

    /// Your newest favourites when there are enough of them, else the sample lines.
    static func sources(shape: [Int], timetable: WidgetTimetable?) -> [BoardSource] {
        let lines = timetable?.lines(picked: Array(repeating: nil, count: shape.count)) ?? []
        guard lines.count == shape.count else { return BoardSource.samples(shape: shape) }
        return zip(lines, shape).map { line, count in
            BoardSource(line: line.shortName, terminals: Array(line.terminals.prefix(count)))
        }
    }
}

/// The carousel's page indicator: the current page dark, the rest light.
private struct PageDots: View {
    let count: Int
    let current: Int

    var body: some View {
        HStack(spacing: 7) {
            ForEach(0 ..< count, id: \.self) { index in
                Circle()
                    .fill(index == current ? AnyShapeStyle(.primary) : AnyShapeStyle(.quaternary))
                    .frame(width: 7, height: 7)
            }
        }
        .animation(DS.Motion.snappy, value: current)
        .accessibilityHidden(true)
    }
}
