import SwiftUI

/// The lines serving a stop, soonest first — the stop view's body. One row per
/// line+direction (`StationLineRow`): the next live bus, or the next scheduled
/// pass when none is out. Reads the station screen's `StopArrivalsModel` and
/// keeps it subscribed while on screen. Tapping a live row moves to that
/// actual bus.
struct StopArrivalsView: View {
    let stopId: Int
    let model: StopArrivalsModel
    let onSelect: (StopArrival) -> Void
    /// Whether the list has scrolled under the pinned header (for its hairline).
    @Binding var scrolled: Bool
    /// Turning the phone sideways shows these lines as a board under this title.
    let boardTitle: String

    @Environment(TransitDataRepository.self) private var repository
    @Environment(\.stationArrivalsSource) private var source
    @EnvironmentObject private var favorites: FavoritesManager
    @State private var firstDeparture: Departure?
    /// Bumped by "Try again" to restart the subscription.
    @State private var attempt = 0
    @State private var bottomInset: CGFloat = 0

    /// Bottom dissolve — shared with the line sheet so the two read the same.
    static let bottomFade: CGFloat = 56

    var body: some View {
        let _: Void = RenderProbe.hit("StopArrivalsView")
        ScrollView {
            TimelineView(StationLine.clock) { context in
                let lines = model.lines(at: AppClock.at(context.date), starred: favorites.favoriteIds)
                VStack(spacing: 0) {
                    if lines.isEmpty, repository.isOffline {
                        offline
                    } else if !model.hasLoaded {
                        ArrivalRowsSkeleton()
                    } else if lines.isEmpty {
                        empty
                    } else {
                        let _: Void = RenderProbe.hit("StopArrivalsView.rows")
                        ForEach(lines) { line in
                            StationLineRow(line: line, onSelect: onSelect)
                                .followable(arrival: line.arrival, stopId: stopId, stopName: repository.stopName(stopId))
                        }
                        estimateNote
                    }
                }
                .animation(.snappy, value: lines)
            }
            .padding(.horizontal)
            .padding(.bottom, Self.bottomFade + DS.Space.s)
        }
        .scrollIndicators(.hidden)
        .onGeometryChange(for: CGFloat.self) { $0.safeAreaInsets.bottom } action: { bottomInset = $0 }
        .bottomFade(Self.bottomFade, overhang: bottomInset)
        // past a point: the inset settles a fraction off the offset while the
        // header and the notice above the list animate
        .onScrollGeometryChange(for: Bool.self) { geo in
            geo.contentOffset.y + geo.contentInsets.top > 1
        } action: { _, isScrolled in
            scrolled = isScrolled
        }
        .task(id: "\(stopId)-\(attempt)") { await model.subscribe(stopId: stopId, from: source) }
        .animation(Skeleton.crossfade, value: model.hasLoaded)
        .sidewaysBoard {
            // the cover takes this view off screen, and its subscription with it
            StationBoard(title: boardTitle, model: model, starred: favorites.favoriteIds)
                .task(id: stopId) { await model.subscribe(stopId: stopId, from: source) }
        }
    }

    @ViewBuilder
    private var empty: some View {
        if repository.liveStatus() == .asleep {
            StatusView.asleep(firstDeparture: firstDeparture)
                .task { firstDeparture = await repository.firstMorningDeparture() }
        } else {
            StatusView.noArrivals
        }
    }

    private var offline: some View {
        StatusView.offline { attempt += 1 }
    }

    private var estimateNote: some View {
        Text("Arrival times are estimates")
            .font(.caption2)
            .fontDesign(.default)
            .foregroundStyle(.tertiary)
            .frame(maxWidth: .infinity, alignment: .center)
            .padding(.top, DS.Space.l)
    }
}

/// `StationLineRow`'s geometry in blocks, so nothing jumps when arrivals land.
struct ArrivalRowsSkeleton: View {
    var count = 4

    var body: some View {
        // the station's sheet rising is their entrance
        SkeletonRows(count: count, fadesIn: false) { index in
            HStack(spacing: DS.Space.card) {
                SkeletonLineNumber(size: 26, index: index)
                    .frame(width: StationLineRow.numberColumn, alignment: .leading)
                SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                Spacer(minLength: DS.Space.s)
                VStack(alignment: .trailing, spacing: 0) {
                    SkeletonText(
                        font: StationLineRow.nextFont(scheduled: false),
                        height: 15,
                        width: index % 3 == 1 ? 34 : 46,
                        cornerRadius: 5
                    )
                    SkeletonText(font: StationLineRow.laterFont, height: 8, width: 64)
                }
            }
            .padding(.vertical, DS.Space.s)
            .overlay(alignment: .bottom) { Hairline() }
        }
    }
}

/// One line+direction at a station, board-style: the coloured line number and
/// where it's headed, then on the right the next bus big in the line colour
/// (minutes while fresh, "~22:58" once its position ages, the scheduled pass
/// in a paler shade) over the two after it as small grey clock times
/// (`StationTimesColumn`). Plain rows split by full-width hairlines; a live
/// row moves to its bus.
struct StationLineRow: View {
    let line: StationLine
    let onSelect: (StopArrival) -> Void

    @State private var tapped = false

    static let numberColumn: CGFloat = 52
    static let laterFont = Font.footnote.weight(.semibold)

    static func nextFont(scheduled: Bool) -> Font {
        .title2.weight(scheduled ? .bold : .heavy)
    }

    var body: some View {
        if let arrival = line.arrival {
            Button {
                tapped.toggle()
                onSelect(arrival)
            } label: {
                row
            }
            .buttonStyle(.plain)
            .sensoryFeedback(.selection, trigger: tapped)
        } else {
            row
        }
    }

    private var row: some View {
        HStack(spacing: DS.Space.card) {
            LineNumber(shortName: line.routeShortName, color: line.color, size: 26)
                .opacity(line.arrival == nil ? StationTimesColumn.scheduledOpacity : 1)
                .frame(width: Self.numberColumn, alignment: .leading)
            Text(line.headsign)
                .font(.headline)
                .foregroundStyle(.primary)
                .lineLimit(1)
            Spacer(minLength: DS.Space.s)
            StationTimesColumn(
                when: line.when,
                later: line.later,
                nextFont: Self.nextFont(scheduled: line.arrival == nil),
                unitFont: .subheadline.weight(.bold),
                laterFont: Self.laterFont
            )
            .foregroundStyle(line.color)
        }
        .padding(.vertical, DS.Space.s)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(.rect)
        .overlay(alignment: .bottom) { Hairline() }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityText)
    }

    private var accessibilityText: String {
        let next = String(localized: "Line \(line.routeShortName) to \(line.headsign), \(line.when.spoken)")
        guard !line.later.isEmpty else {
            return next
        }
        return next + ", " + String(localized: "then \(line.later.map(\.spoken).joined(separator: ", "))")
    }
}
