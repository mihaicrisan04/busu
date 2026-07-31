import SwiftUI

/// The hero block in a route view: a "Departs from ⟨origin⟩ in" lead-in over the
/// next few scheduled departures as colored countdown cards. Route view only — a
/// live bus has already departed, so the host hides this for a tapped vehicle.
struct NextDeparturesSection: View {
    let schedule: [PlainSchedule]
    let directionId: Int
    let originStopName: String?
    let color: Color

    /// Today's departures for this direction (CTP timetable).
    private var departures: [Departure] {
        schedule
            .first { $0.serviceDay == ServiceDay.current.rawValue }?
            .departures(directionId: directionId) ?? []
    }

    var body: some View {
        if !departures.isEmpty {
            VStack(alignment: .leading, spacing: DS.Space.s) {
                if let originStopName {
                    LeadInSubtitle {
                        Text("Departs from")
                        Text(originStopName)
                            .font(.headline)
                            .foregroundStyle(.primary)
                        Text("in")
                    }
                }
                cards
            }
        }
    }

    private var cards: some View {
        TimelineView(.everyMinute) { context in
            let now = context.date.minutesOfDay
            let upcoming = Array(departures.filter { $0.minutesOfDay >= now }.prefix(3))
            HStack(spacing: DS.Space.m) {
                if upcoming.isEmpty {
                    DepartureCard(minutes: nil, highlighted: true, color: color)
                } else {
                    ForEach(Array(upcoming.enumerated()), id: \.element.id) { index, dep in
                        DepartureCard(minutes: dep.minutesOfDay - now, highlighted: index == 0, color: color)
                    }
                }
            }
        }
    }
}

/// One next-departure tile — minutes-until-departure on a route-coloured lit
/// card. The next one is highlighted (full colour); the rest are dimmed.
struct DepartureCard: View {
    let minutes: Int?
    let highlighted: Bool
    let color: Color

    var body: some View {
        let parts = minutes.map(Countdown.parts)
        VStack(spacing: 2) {
            Text(parts?.value ?? "—")
                .font(.system(size: 32, weight: .heavy, design: .rounded))
                .monospacedDigit()
                .contentTransition(.numericText(value: Double(minutes ?? 0)))
                .animation(DS.Motion.snappy, value: minutes)
            // hidden (not removed) when the value carries the unit, so the
            // three cards keep the same height
            Text(parts?.unit ?? "minutes")
                .font(.caption.weight(.semibold))
                .opacity(parts?.unit == nil ? 0 : 1)
            Text(minutes == nil ? "NONE TODAY" : "SCHEDULED")
                .font(.system(size: 9, weight: .heavy))
                .tracking(0.5)
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(.white.opacity(0.22), in: .capsule)
                .padding(.top, 3)
        }
        .foregroundStyle(.white)
        .frame(maxWidth: .infinity)
        .padding(.vertical, DS.Space.card)
        .background(
            (highlighted ? color : color.opacity(0.55)).gradient,
            in: .rect(cornerRadius: DS.Radii.card)
        )
        .litCard(cornerRadius: DS.Radii.card)
    }
}
