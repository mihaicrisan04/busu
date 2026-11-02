import SwiftUI

/// A starred station on the Schedules board: its name and the next bus of up
/// to three lines heading through, live from the station's arrivals feed.
/// Tapping it opens the station sheet.
struct FavoriteStationCard: View {
    let station: FavoriteStation
    let action: () -> Void

    @StateObject private var model = StopArrivalsModel()
    @EnvironmentObject private var repository: TransitDataRepository

    static let rowLimit = 3

    private var next: [StopArrival] {
        model.arrivals.nextPerLine(limit: Self.rowLimit)
    }

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: DS.Space.s) {
                Text(station.name)
                    .font(.headline.bold())
                    .foregroundStyle(.primary)
                    .lineLimit(1)
                board
            }
            .padding(DS.Space.card)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.cardInterior, in: .rect(cornerRadius: DS.Radii.card))
            .litCard(cornerRadius: DS.Radii.card)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .task(id: station.stopId) { await model.subscribe(stopId: station.stopId) }
        .animation(DS.Motion.snappy, value: next)
        .animation(Skeleton.crossfade, value: model.hasLoaded)
    }

    @ViewBuilder
    private var board: some View {
        if next.isEmpty, repository.isOffline {
            note("Can’t reach the server")
        } else if !model.hasLoaded {
            SkeletonRows(count: 2) { index in
                SkeletonText(font: .subheadline, height: 10, fraction: Skeleton.width(index))
            }
        } else if next.isEmpty {
            note("No buses approaching right now")
        } else {
            ForEach(next, id: \.lineKey) { StationArrivalLine(arrival: $0) }
        }
    }

    private func note(_ text: LocalizedStringKey) -> some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(.secondary)
    }
}

/// One line on a station card: number, headsign, minutes out in the line colour.
private struct StationArrivalLine: View {
    let arrival: StopArrival

    var body: some View {
        HStack(spacing: DS.Space.m) {
            LineNumber(shortName: arrival.routeShortName, color: arrival.color, size: 20)
                .frame(width: 44, alignment: .leading)
            Text(arrival.headsign)
                .font(.subheadline)
                .foregroundStyle(.primary)
                .lineLimit(1)
            Spacer(minLength: DS.Space.s)
            Text(arrival.etaMinutes.shortMinutes)
                .font(.subheadline.weight(.heavy))
                .monospacedDigit()
                .foregroundStyle(arrival.color)
                .contentTransition(.numericText(value: Double(arrival.etaMinutes)))
                .animation(DS.Motion.snappy, value: arrival.etaMinutes)
        }
    }
}

extension StopArrival {
    /// One line in one direction — a headsign is a direction.
    var lineKey: String {
        "\(routeId)|\(headsign)"
    }
}

extension [StopArrival] {
    /// The soonest bus of each line and direction, soonest first.
    func nextPerLine(limit: Int) -> [StopArrival] {
        var seen = Set<String>()
        return sorted { $0.etaMinutes < $1.etaMinutes }
            .filter { seen.insert($0.lineKey).inserted }
            .prefix(limit)
            .map(\.self)
    }
}
