import SwiftUI

/// The lines serving a stop, soonest first — the stop view's body. One row per
/// line+direction (`StationLineRow`): the next live bus, or the next scheduled
/// pass when none is out. Reactive via `StopArrivalsModel`. Tapping a live row
/// moves to that actual bus.
struct StopArrivalsView: View {
    let stopId: Int
    let onSelect: (StopArrival) -> Void
    /// Reports whether the list has scrolled under a pinned header (for its hairline).
    var scrolled: Binding<Bool>?
    /// Turning the phone sideways shows these lines as a board under this title.
    var boardTitle: String?

    @StateObject private var model = StopArrivalsModel()
    @EnvironmentObject private var repository: TransitDataRepository
    @State private var firstDeparture: Departure?
    /// Bumped by "Try again" to restart the subscription.
    @State private var attempt = 0
    @State private var bottomInset: CGFloat = 0

    /// Bottom dissolve — shared with the line sheet so the two read the same.
    static let bottomFade: CGFloat = 56

    var body: some View {
        ScrollView {
            TimelineView(StationLine.clock) { context in
                let lines = model.lines(at: context.date)
                VStack(spacing: 0) {
                    if lines.isEmpty, repository.isOffline {
                        offline
                    } else if !model.hasLoaded {
                        ArrivalRowsSkeleton()
                    } else if lines.isEmpty {
                        empty
                    } else {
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
        .onScrollGeometryChange(for: Bool.self) { geo in
            geo.contentOffset.y + geo.contentInsets.top > 0
        } action: { _, isScrolled in
            scrolled?.wrappedValue = isScrolled
        }
        .task(id: "\(stopId)-\(attempt)") { await model.subscribe(stopId: stopId) }
        .animation(Skeleton.crossfade, value: model.hasLoaded)
        .sidewaysBoard(isEnabled: boardTitle != nil) {
            // the cover takes this view off screen, and its subscription with it
            StationBoard(title: boardTitle ?? "", model: model)
                .task(id: stopId) { await model.subscribe(stopId: stopId) }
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
        SkeletonRows(count: count) { index in
            HStack(spacing: DS.Space.card) {
                SkeletonLineNumber(size: 26, index: index)
                    .frame(width: StationLineRow.numberColumn, alignment: .leading)
                SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                Spacer(minLength: DS.Space.s)
                SkeletonText(
                    font: .title3.weight(.heavy),
                    height: 14,
                    width: index % 3 == 1 ? 30 : 40,
                    cornerRadius: 5
                )
            }
            .padding(.vertical, DS.Space.card)
            .overlay(alignment: .bottom) { Hairline() }
        }
    }
}

/// Stop arrivals presented as its own sheet — from a map station tap, a
/// starred station or a station search. Wraps `StopArrivalsView` under the
/// same pinned header as the line sheet, with the station's star.
struct StationArrivalsSheet: View {
    let station: PlainStop
    var origin: AnalyticsEvent.StopViewOrigin = .mapStation
    let onSelect: (StopArrival) -> Void
    let onClose: () -> Void

    @Environment(FavoriteStationsStore.self) private var favoriteStations
    @State private var scrolled = false

    var body: some View {
        ZStack {
            Color(.systemGroupedBackground).ignoresSafeArea()
            StopArrivalsView(
                stopId: station.stopId,
                onSelect: onSelect,
                scrolled: $scrolled,
                boardTitle: station.stopName
            )
        }
        .safeAreaInset(edge: .top, spacing: 0) {
            SheetHeader(scrolled: scrolled) {
                EmptyView()
            } title: {
                Text(station.stopName)
            } trailing: {
                HeaderWatchButton(station: station)
                HeaderStarButton(isFavorite: favoriteStations.isFavorite(station.stopId)) {
                    favoriteStations.toggle(stopId: station.stopId, name: station.stopName)
                }
                HeaderGlassButton(systemImage: "xmark", action: onClose)
                    .accessibilityLabel("Close")
            }
        }
        .fontDesign(.rounded)
        .onAppear { Telemetry.track(.stopViewed(from: origin)) }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

/// Puts the station's next lines on the lock screen as a Live Activity, or
/// takes them off. Hidden while Live Activities are turned off.
private struct HeaderWatchButton: View {
    let station: PlainStop

    private var liveActivities: LiveActivityController {
        .shared
    }

    private var isWatching: Bool {
        liveActivities.watchedStopId == station.stopId
    }

    var body: some View {
        if liveActivities.areEnabled {
            HeaderGlassButton(
                systemImage: isWatching ? "bell.fill" : "bell",
                tint: isWatching ? Color.forRouteType(11) : .primary
            ) {
                if isWatching {
                    liveActivities.stopWatching()
                } else {
                    liveActivities.watch(stopId: station.stopId, stopName: station.stopName)
                }
            }
            .accessibilityLabel(isWatching ? "Remove from Lock Screen" : "Show on Lock Screen")
            .sensoryFeedback(.selection, trigger: isWatching)
        }
    }
}

/// One line+direction at a station, board-style: the coloured line number and
/// where it's headed, then on the right the next bus big in the line colour
/// (minutes while fresh, "~22:58" once its position ages) with the one after
/// small beneath, or the next scheduled pass as a grey clock time ("~22:58"
/// unless it's the published departure). Plain rows split by full-width
/// hairlines; a live row moves to its bus.
struct StationLineRow: View {
    let line: StationLine
    let onSelect: (StopArrival) -> Void

    @State private var tapped = false

    static let numberColumn: CGFloat = 52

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
                .frame(width: Self.numberColumn, alignment: .leading)
            Text(line.headsign)
                .font(.headline)
                .foregroundStyle(.primary)
                .lineLimit(1)
            Spacer(minLength: DS.Space.s)
            when
        }
        .padding(.vertical, DS.Space.card)
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(.rect)
        .overlay(alignment: .bottom) { Hairline() }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityText)
    }

    private var when: some View {
        VStack(alignment: .trailing, spacing: 0) {
            WhenText(when: line.when) { Text($0.shortMinutes) }
                .font(.title3.weight(line.arrival == nil ? .semibold : .heavy))
                .foregroundStyle(line.color)
            if let following = line.followingWhen {
                WhenText(when: following) { Text($0.shortMinutes) }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
        }
    }

    private var accessibilityText: String {
        let next = String(localized: "Line \(line.routeShortName) to \(line.headsign), \(Self.spoken(line.when))")
        guard let following = line.followingWhen else {
            return next
        }
        return next + ", " + String(localized: "then \(Self.spoken(following))")
    }

    private static func spoken(_ when: StationCountdown.When) -> String {
        switch when {
        case let .minutes(minutes):
            minutes <= 0 ? String(localized: "arriving now") : String(localized: "\(minutes) minutes")
        case let .countdown(arrival):
            spoken(.minutes(StationCountdown.minutes(until: arrival, from: .now)))
        case let .estimated(date):
            String(localized: "about \(CityClock.string(date))")
        case let .scheduled(date, exact):
            exact
                ? String(localized: "scheduled at \(CityClock.string(date))")
                : String(localized: "scheduled at about \(CityClock.string(date))")
        }
    }
}
