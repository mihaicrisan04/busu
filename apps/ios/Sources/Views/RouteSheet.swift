import SwiftUI

struct RouteSheet: View {
    let vehicle: Vehicle
    let route: LocalRoute?
    let stops: [PlainStopWithTime]
    let isLoading: Bool
    let isDownloadingShape: Bool
    let isFavorite: Bool
    let onToggleFavorite: () -> Void
    let onClose: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            handle
            header
            if let route = route {
                vehicleInfo
                if isDownloadingShape {
                    downloadingShape
                }
                Divider()
                if isLoading && stops.isEmpty {
                    loadingStops
                } else {
                    stopsList(color: route.color)
                }
            } else {
                loadingHeader
            }
        }
    }

    private var handle: some View {
        Capsule()
            .fill(Color(.systemGray4))
            .frame(width: 36, height: 5)
            .padding(.top, 8)
    }

    private var header: some View {
        HStack(alignment: .top, spacing: 12) {
            if let route = route {
                routeBadge(route)
                routeInfo(route)
            } else {
                ProgressView()
                    .frame(width: 56, height: 56)
                VStack(alignment: .leading, spacing: 4) {
                    Text("Loading...")
                        .font(.headline)
                    Text(vehicle.label ?? "Vehicle")
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                }
            }
            Spacer()
            actions
        }
        .padding()
    }

    private func routeBadge(_ route: LocalRoute) -> some View {
        Text(route.shortName)
            .font(.system(size: 20, weight: .bold))
            .foregroundColor(.white)
            .frame(width: 56, height: 56)
            .background(route.color)
            .cornerRadius(12)
    }

    private func routeInfo(_ route: LocalRoute) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(route.longName)
                .font(.headline)
                .lineLimit(2)
            Text(route.typeLabel)
                .font(.subheadline)
                .foregroundColor(.secondary)
        }
    }

    private var downloadingShape: some View {
        HStack(spacing: 8) {
            ProgressView()
                .scaleEffect(0.8)
            Text("Downloading route shape...")
                .font(.caption)
                .foregroundColor(.secondary)
        }
        .padding(.horizontal)
        .padding(.bottom, 8)
    }

    private var actions: some View {
        HStack(spacing: 12) {
            if route != nil {
                Button(action: onToggleFavorite) {
                    Image(systemName: isFavorite ? "star.fill" : "star")
                        .font(.title2)
                        .foregroundColor(isFavorite ? .yellow : .gray)
                }
            }
            Button(action: onClose) {
                Image(systemName: "xmark.circle.fill")
                    .font(.title2)
                    .foregroundColor(.gray)
            }
        }
    }

    private var vehicleInfo: some View {
        HStack(spacing: 12) {
            InfoPill(icon: "speedometer", value: speedText, label: "Speed")
            if let label = vehicle.label {
                InfoPill(icon: "number", value: label, label: "Vehicle")
            }
            if vehicle.wheelchairAccessible == "1" {
                InfoPill(icon: "figure.roll", value: "Yes", label: "Accessible")
            }
            Spacer()
        }
        .padding(.horizontal)
        .padding(.bottom, 12)
    }

    private var speedText: String {
        if let speed = vehicle.speed {
            return "\(Int(speed)) km/h"
        }
        return "—"
    }

    private var loadingHeader: some View {
        VStack(spacing: 16) {
            ProgressView()
            Text("Loading route details...")
                .font(.subheadline)
                .foregroundColor(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 40)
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

    private func stopsList(color: Color) -> some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                ForEach(Array(stops.enumerated()), id: \.element.id) { idx, stop in
                    StopRow(stop: stop, isLast: idx == stops.count - 1, color: color)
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
