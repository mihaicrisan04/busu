import SwiftUI

struct RouteSheet: View {
    let selection: RouteSelection
    let route: LocalRoute?
    let bundle: RouteBundle?
    let vehicle: Vehicle?
    let stops: [PlainStopWithTime]
    let isLoading: Bool
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    let onClose: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            handle
            header
            vehicleInfo
            Divider()
            if isLoading, stops.isEmpty {
                loadingStops
            } else if stops.isEmpty {
                scheduleUnavailable
            } else {
                stopsList
            }
        }
    }

    private var longName: String? {
        bundle?.route.routeLongName ?? route?.longName
    }

    private var handle: some View {
        Capsule()
            .fill(Color(.systemGray4))
            .frame(width: 36, height: 5)
            .padding(.top, 8)
    }

    private var header: some View {
        HStack(alignment: .top, spacing: 12) {
            Text(selection.shortName)
                .font(.system(size: 20, weight: .bold))
                .foregroundColor(.white)
                .frame(width: 56, height: 56)
                .background(selection.color)
                .cornerRadius(12)
            VStack(alignment: .leading, spacing: 4) {
                Text(longName ?? selection.typeLabel)
                    .font(.headline)
                    .lineLimit(2)
                if longName != nil {
                    Text(selection.typeLabel)
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                }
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
                    .foregroundColor(isFavorite ? .yellow : .gray)
            }
            Button(action: onClose) {
                Image(systemName: "xmark.circle.fill")
                    .font(.title2)
                    .foregroundColor(.gray)
            }
        }
    }

    @ViewBuilder
    private var vehicleInfo: some View {
        if let vehicle {
            HStack(spacing: 12) {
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
                Spacer()
            }
            .padding(.horizontal)
            .padding(.bottom, 12)
        }
    }

    private func speedText(_ vehicle: Vehicle) -> String {
        if let speed = vehicle.speed {
            return "\(Int(speed)) km/h"
        }
        return "—"
    }

    private var loadingStops: some View {
        VStack(spacing: 16) {
            ProgressView()
            Text("Loading stops...")
                .font(.caption)
                .foregroundColor(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 32)
    }

    private var scheduleUnavailable: some View {
        VStack(spacing: 8) {
            Image(systemName: "clock.badge.questionmark")
                .font(.system(size: 28))
                .foregroundColor(.secondary)
            Text("Schedule unavailable")
                .font(.subheadline)
                .foregroundColor(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 32)
    }

    private var stopsList: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                ForEach(Array(stops.enumerated()), id: \.element.id) { idx, stop in
                    StopRow(stop: stop, isLast: idx == stops.count - 1, color: selection.color)
                }
            }
            .padding(.horizontal)
        }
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
                .foregroundColor(.secondary)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color(.systemGray6))
        .cornerRadius(8)
    }
}

struct StopRow: View {
    let stop: PlainStopWithTime
    let isLast: Bool
    let color: Color

    var body: some View {
        HStack(spacing: 12) {
            timeline
            VStack(alignment: .leading, spacing: 2) {
                Text(stop.stopName)
                    .font(.subheadline)
                if let time = stop.arrivalTime {
                    Text(formatTime(time))
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
            }
            Spacer()
        }
        .padding(.vertical, 8)
    }

    private var timeline: some View {
        VStack(spacing: 0) {
            Circle()
                .fill(color)
                .frame(width: 10, height: 10)
            if !isLast {
                Rectangle()
                    .fill(color.opacity(0.3))
                    .frame(width: 2, height: 30)
            }
        }
    }

    private func formatTime(_ time: String) -> String {
        let parts = time.components(separatedBy: ":")
        guard parts.count >= 2 else { return time }
        return "\(parts[0]):\(parts[1])"
    }
}
