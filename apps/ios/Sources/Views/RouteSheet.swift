import SwiftUI

struct RouteSheet: View {
    let selection: RouteSelection
    let route: LocalRoute?
    let bundle: RouteBundle?
    let vehicle: Vehicle?
    let stops: [PlainStopWithTime]
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    let onClose: () -> Void

    @State private var stopsExpanded = false
    @State private var closeFeedback = false

    var body: some View {
        VStack(spacing: 0) {
            header
                .padding(.top, 8)
            ScrollView {
                VStack(spacing: 16) {
                    if vehicle != nil {
                        Card { vehicleInfo }
                    }
                    Card {
                        ScheduleSection(schedule: schedule, isLoading: isLoading, color: selection.color)
                    }
                    if !stops.isEmpty || isLoading {
                        Card { stopsSection }
                    }
                    Card { detailsSection }
                }
                .padding(.horizontal)
                .padding(.bottom, 24)
            }
        }
        .background(Color(.systemGroupedBackground))
    }

    private var longName: String? {
        bundle?.route.routeLongName ?? route?.longName
    }

    private var header: some View {
        HStack(alignment: .top, spacing: 12) {
            Text(selection.shortName)
                .font(.system(size: 20, weight: .bold, design: .rounded))
                .foregroundStyle(.white)
                .frame(width: 56, height: 56)
                .background(selection.color, in: .rect(cornerRadius: 14))
            VStack(alignment: .leading, spacing: 4) {
                Text(longName ?? selection.typeLabel)
                    .font(.headline)
                    .lineLimit(2)
                    .minimumScaleFactor(0.8)
                Text(selection.typeLabel)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .fontDesign(.default)
            }
            Spacer()
            actions
        }
        .padding()
    }

    private var actions: some View {
        HStack(spacing: 12) {
            Button(action: onToggleFavorite) {
                Image(systemName: isFavorite ? "star.fill" : "star")
                    .font(.title2)
                    .foregroundStyle(isFavorite ? .yellow : .gray)
            }
            .sensoryFeedback(.selection, trigger: isFavorite)
            Button {
                closeFeedback.toggle()
                onClose()
            } label: {
                Image(systemName: "xmark.circle.fill")
                    .font(.system(size: 32))
                    .symbolRenderingMode(.hierarchical)
                    .foregroundStyle(.gray)
            }
            .sensoryFeedback(.impact, trigger: closeFeedback)
            .accessibilityLabel("Close")
        }
    }

    private var vehicleInfo: some View {
        FlowLayout(spacing: 10) {
            if let vehicle {
                InfoPill(icon: "speedometer", value: speedText(vehicle), label: "Speed")
                if let label = vehicle.label {
                    InfoPill(icon: "number", value: label, label: "Vehicle")
                }
                if vehicle.isWheelchairAccessible {
                    InfoPill(icon: "figure.roll", value: "Yes", label: "Accessible")
                }
                if vehicle.isBikeAccessible {
                    InfoPill(icon: "bicycle", value: "Yes", label: "Bikes")
                }
            }
        }
    }

    private func speedText(_ vehicle: Vehicle) -> String {
        if let speed = vehicle.speed {
            return "\(Int(speed)) km/h"
        }
        return "—"
    }

    @ViewBuilder
    private var stopsSection: some View {
        if !stops.isEmpty {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("Stops")
                        .font(.headline)
                    Spacer()
                    Text("\(stops.count)")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                if stopsExpanded {
                    expandedStops
                } else {
                    collapsedStops
                }
            }
        } else if isLoading {
            VStack(alignment: .leading, spacing: 12) {
                Text("Stops")
                    .font(.headline)
                ProgressView()
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
            }
        }
    }

    private var collapsedStops: some View {
        Button {
            withAnimation(.snappy) { stopsExpanded = true }
        } label: {
            VStack(alignment: .leading, spacing: 10) {
                stopRailRow(dot: true) {
                    Text(stops.first?.stopName ?? "—")
                        .font(.subheadline.weight(.semibold))
                }
                stopRailRow(dot: false) {
                    HStack(spacing: 6) {
                        Text("\(max(stops.count - 2, 0)) stops between")
                            .foregroundStyle(.secondary)
                            .fontDesign(.default)
                        Spacer()
                        Text("Show all")
                        Image(systemName: "chevron.down")
                            .font(.caption)
                    }
                    .font(.subheadline)
                    .foregroundStyle(selection.color)
                }
                stopRailRow(dot: true) {
                    Text(stops.last?.stopName ?? "—")
                        .font(.subheadline.weight(.semibold))
                }
            }
        }
        .buttonStyle(.plain)
    }

    private func stopRailRow(dot: Bool, @ViewBuilder content: () -> some View) -> some View {
        HStack(alignment: .center, spacing: 14) {
            Group {
                if dot {
                    Circle()
                        .fill(selection.color)
                        .frame(width: 11, height: 11)
                } else {
                    VStack(spacing: 3) {
                        ForEach(0 ..< 3) { _ in
                            Circle()
                                .fill(selection.color.opacity(0.4))
                                .frame(width: 3, height: 3)
                        }
                    }
                }
            }
            .frame(width: 12)
            content()
            Spacer(minLength: 0)
        }
    }

    private var expandedStops: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(stops.enumerated()), id: \.element.id) { idx, stop in
                StopRow(
                    name: stop.stopName,
                    isFirst: idx == 0,
                    isLast: idx == stops.count - 1,
                    color: selection.color
                )
            }
            Button {
                withAnimation(.snappy) { stopsExpanded = false }
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "chevron.up").font(.caption)
                    Text("Show less")
                }
                .font(.subheadline)
                .foregroundStyle(selection.color)
            }
            .buttonStyle(.plain)
            .padding(.top, 10)
            .padding(.leading, 26)
        }
    }

    private var detailsSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Details")
                .font(.headline)
            detailRow("Type", selection.typeLabel)
            if !stops.isEmpty {
                detailRow("Stops", "\(stops.count)")
            }
            if let access = accessibilityText {
                detailRow("Accessibility", access)
            }
            if let desc = bundle?.route.routeDesc, !desc.isEmpty {
                detailRow("About", desc)
            }
            detailRow("Data", "Tranzy · CTP Cluj")
        }
    }

    private var accessibilityText: String? {
        guard let trips = bundle?.trips, !trips.isEmpty else { return nil }
        let wheelchair = trips.contains { $0.wheelchairAccessible == 1 }
        let bikes = trips.contains { $0.bikesAllowed == 1 }
        switch (wheelchair, bikes) {
        case (true, true): return "Wheelchair · Bikes"
        case (true, false): return "Wheelchair accessible"
        case (false, true): return "Bikes allowed"
        case (false, false): return nil
        }
    }

    private func detailRow(_ label: String, _ value: String) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label)
                .foregroundStyle(.secondary)
            Spacer()
            Text(value)
                .multilineTextAlignment(.trailing)
        }
        .font(.subheadline)
        .fontDesign(.default)
    }
}

struct InfoPill: View {
    let icon: String
    let value: String
    let label: String

    var body: some View {
        VStack(spacing: 2) {
            HStack(spacing: 4) {
                Image(systemName: icon)
                    .font(.caption)
                Text(value)
                    .font(.subheadline.bold())
            }
            Text(label)
                .font(.caption2)
                .foregroundStyle(.secondary)
                .fontDesign(.default)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color(.systemGray6), in: .rect(cornerRadius: 8))
    }
}

struct StopRow: View {
    let name: String
    let isFirst: Bool
    let isLast: Bool
    let color: Color

    var body: some View {
        HStack(alignment: .center, spacing: 14) {
            timeline
            Text(name)
                .font(.subheadline)
                .fontWeight(isFirst || isLast ? .semibold : .regular)
            Spacer(minLength: 0)
        }
    }

    private var timeline: some View {
        VStack(spacing: 0) {
            Rectangle()
                .fill(isFirst ? Color.clear : color.opacity(0.4))
                .frame(width: 2, height: 16)
            Circle()
                .fill(color)
                .frame(width: isFirst || isLast ? 11 : 7, height: isFirst || isLast ? 11 : 7)
            Rectangle()
                .fill(isLast ? Color.clear : color.opacity(0.4))
                .frame(width: 2, height: 16)
        }
        .frame(width: 12)
    }
}
