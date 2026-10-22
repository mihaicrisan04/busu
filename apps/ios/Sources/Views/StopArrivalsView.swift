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

    /// Bottom dissolve — shared with the line sheet so the two read the same.
    static let bottomFade: CGFloat = 56

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                if !model.hasLoaded {
                    loading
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
        .bottomFade(Self.bottomFade)
        .onScrollGeometryChange(for: Bool.self) { geo in
            geo.contentOffset.y + geo.contentInsets.top > 0
        } action: { _, isScrolled in
            scrolled?.wrappedValue = isScrolled
        }
        .task(id: stopId) { await model.subscribe(stopId: stopId) }
        .animation(.snappy, value: model.arrivals)
    }

    private var loading: some View {
        ProgressView()
            .frame(maxWidth: .infinity)
            .padding(.top, DS.Space.xl)
    }

    private var empty: some View {
        VStack(spacing: DS.Space.s) {
            Image(systemName: "bus")
                .font(.title2)
                .foregroundStyle(.tertiary)
            Text("No buses approaching right now")
                .font(.subheadline)
                .fontDesign(.default)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.top, DS.Space.xl)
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

/// Stop arrivals presented as its own sheet — from a map station tap. Wraps
/// `StopArrivalsView` under the same pinned header as the line sheet.
struct StationArrivalsSheet: View {
    let station: PlainStop
    let onSelect: (StopArrival) -> Void
    let onClose: () -> Void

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
                HeaderGlassButton(systemImage: "xmark", action: onClose)
                    .accessibilityLabel("Close")
            }
        }
        .fontDesign(.rounded)
        .onAppear { Telemetry.track(.stopViewed(from: .mapStation)) }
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

    private let numberColumn: CGFloat = 52

    var body: some View {
        Button {
            tapped.toggle()
            action()
        } label: {
            HStack(spacing: DS.Space.card) {
                LineNumber(shortName: arrival.routeShortName, color: arrival.color, size: 26)
                    .frame(width: numberColumn, alignment: .leading)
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
