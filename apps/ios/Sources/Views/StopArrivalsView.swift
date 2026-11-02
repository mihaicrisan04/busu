import SwiftUI

/// Live, ETA-ordered list of buses approaching a stop — the stop view's body.
/// Search-tab card styling (`LineCard`-like rows): coloured line number, headsign,
/// and the ETA in the line's colour. Reactive via `StopArrivalsModel`. Tapping a
/// row moves to that actual bus.
struct StopArrivalsView: View {
    let stopId: Int
    let onSelect: (StopArrival) -> Void
    /// Reports whether the list has scrolled under a pinned header (for its hairline).
    var scrolled: Binding<Bool>?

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
            VStack(spacing: 0) {
                if model.arrivals.isEmpty, repository.isOffline {
                    offline
                } else if !model.hasLoaded {
                    ArrivalRowsSkeleton()
                } else if model.arrivals.isEmpty {
                    empty
                } else {
                    ForEach(model.arrivals) { arrival in
                        ArrivalRow(arrival: arrival) { onSelect(arrival) }
                    }
                    estimateNote
                }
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
        .animation(.snappy, value: model.arrivals)
        .animation(Skeleton.crossfade, value: model.hasLoaded)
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

/// `ArrivalRow`'s geometry in blocks, so nothing jumps when arrivals land.
struct ArrivalRowsSkeleton: View {
    var count = 4

    var body: some View {
        SkeletonRows(count: count) { index in
            HStack(spacing: DS.Space.card) {
                SkeletonLineNumber(size: 26, index: index)
                    .frame(width: ArrivalRow.numberColumn, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                    SkeletonText(font: .subheadline, height: 10, fraction: Skeleton.width(index, line: 1) * 0.5)
                }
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
            StopArrivalsView(stopId: station.stopId, onSelect: onSelect, scrolled: $scrolled)
        }
        .safeAreaInset(edge: .top, spacing: 0) {
            SheetHeader(scrolled: scrolled) {
                EmptyView()
            } title: {
                Text(station.stopName)
            } trailing: {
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

/// One approaching bus, board-style: the coloured line number, where it's
/// headed and how far out it is, the ETA on the right in the line colour (the
/// same voice as the schedules countdown). Plain rows split by full-width
/// hairlines.
private struct ArrivalRow: View {
    let arrival: StopArrival
    let action: () -> Void

    @State private var tapped = false

    static let numberColumn: CGFloat = 52

    var body: some View {
        Button {
            tapped.toggle()
            action()
        } label: {
            HStack(spacing: DS.Space.card) {
                LineNumber(shortName: arrival.routeShortName, color: arrival.color, size: 26)
                    .frame(width: Self.numberColumn, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    Text(arrival.headsign)
                        .font(.headline)
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Text(stopsAwayLabel)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                Spacer(minLength: DS.Space.s)
                eta
            }
            .padding(.vertical, DS.Space.card)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(.rect)
            .overlay(alignment: .bottom) { Hairline() }
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.selection, trigger: tapped)
        .accessibilityLabel("Line \(arrival.routeShortName) to \(arrival.headsign), \(etaAccessibility)")
    }

    private var stopsAwayLabel: String {
        arrival.stopsAway == 0
            ? String(localized: "at the stop")
            : String(localized: "\(arrival.stopsAway) stops away")
    }

    private var eta: some View {
        Text(arrival.etaMinutes.shortMinutes)
            .font(.title3.weight(.heavy))
            .monospacedDigit()
            .foregroundStyle(arrival.color)
            .contentTransition(.numericText(value: Double(arrival.etaMinutes)))
            .animation(DS.Motion.snappy, value: arrival.etaMinutes)
    }

    private var etaAccessibility: String {
        arrival.etaMinutes <= 0
            ? String(localized: "arriving now")
            : String(localized: "\(arrival.etaMinutes) minutes")
    }
}
