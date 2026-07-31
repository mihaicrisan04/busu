import SwiftUI

/// Live, ETA-ordered list of buses approaching a stop — the stop view's body.
/// Search-tab card styling (`LineCard`-like rows): coloured line number, headsign,
/// and the ETA in the line's colour. Reactive via `StopArrivalsModel`. Tapping a
/// row moves to that actual bus.
struct StopArrivalsView: View {
    let stopId: Int
    let onSelect: (StopArrival) -> Void

    @StateObject private var model = StopArrivalsModel()

    var body: some View {
        ScrollView {
            VStack(spacing: DS.Space.m) {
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
            .padding(.top, DS.Space.s)
            .padding(.bottom, DS.Space.xl)
        }
        .scrollIndicators(.hidden)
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
            .padding(.top, DS.Space.xs)
    }
}

/// Stop arrivals presented as its own sheet — from a map station tap. Wraps
/// `StopArrivalsView` with the station name in the nav bar and a close button.
struct StationArrivalsSheet: View {
    let station: PlainStop
    let onSelect: (StopArrival) -> Void
    let onClose: () -> Void

    var body: some View {
        NavigationStack {
            ZStack {
                Color(.systemGroupedBackground).ignoresSafeArea()
                StopArrivalsView(stopId: station.stopId, onSelect: onSelect)
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    Text(station.stopName)
                        .font(.headline)
                        .lineLimit(1)
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button(action: onClose) {
                        Image(systemName: "xmark")
                    }
                    .accessibilityLabel("Close")
                }
            }
        }
        .fontDesign(.rounded)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

/// One approaching bus — coloured line number, destination + stops-away, and the
/// ETA in the line's colour. Full-width tappable, on a lit card surface.
private struct ArrivalRow: View {
    let arrival: StopArrival
    let action: () -> Void

    @State private var tapped = false

    var body: some View {
        Button {
            tapped.toggle()
            action()
        } label: {
            HStack(spacing: DS.Space.card) {
                LineNumber(shortName: arrival.routeShortName, color: arrival.color, size: 26)
                    .frame(width: 52, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    Text(arrival.headsign)
                        .font(.headline)
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Text(stopsAwayLabel)
                        .font(.caption)
                        .fontDesign(.default)
                        .foregroundStyle(.secondary)
                }
                Spacer(minLength: DS.Space.s)
                eta
            }
            .padding(.horizontal, DS.Space.card)
            .padding(.vertical, DS.Space.m)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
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

    @ViewBuilder
    private var eta: some View {
        if arrival.etaMinutes <= 0 {
            Text("now")
                .font(.headline.weight(.heavy))
                .foregroundStyle(arrival.color)
        } else {
            HStack(alignment: .firstTextBaseline, spacing: 3) {
                Text("\(arrival.etaMinutes)")
                    .font(.title2.weight(.heavy))
                    .monospacedDigit()
                    .contentTransition(.numericText(value: Double(arrival.etaMinutes)))
                Text("min")
                    .font(.caption.weight(.semibold))
            }
            .foregroundStyle(arrival.color)
            .animation(DS.Motion.snappy, value: arrival.etaMinutes)
        }
    }

    private var etaAccessibility: String {
        arrival.etaMinutes <= 0
            ? String(localized: "arriving now")
            : String(localized: "\(arrival.etaMinutes) minutes")
    }
}
