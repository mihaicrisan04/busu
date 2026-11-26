import SwiftUI

/// A station's next buses on one line, "25 1m  24B 5m  29S now": each line
/// number in its mode colour with its time beside it, live minutes in
/// primary, aging and timetable times in grey ("~9:52"). Lines come in the
/// given order and the trailing ones drop when the width runs out, never
/// truncated or wrapped. Each place in the strip stays put: when the order
/// changes, its line number and time roll to the new ones. While loading,
/// offline or with nothing coming, it keeps the height of one bus.
struct BusStrip: View {
    let lines: [StationLine]
    var isLoading = false
    /// The line number's point size; the time is set smaller beside it.
    var size: CGFloat = 17

    @EnvironmentObject private var repository: TransitDataRepository

    /// More than ever fit a phone's width, so the fitting stays cheap.
    private static let maxShown = 8

    var body: some View {
        ZStack(alignment: .leading) {
            LineNumber(shortName: "0", color: .clear, size: size).hidden()
            content
        }
        .animation(DS.Motion.snappy, value: lines)
        .animation(Skeleton.crossfade, value: isLoading)
    }

    @ViewBuilder
    private var content: some View {
        if !lines.isEmpty {
            FlowLayout(spacing: size * 0.7, maxRows: 1) {
                ForEach(Array(lines.prefix(Self.maxShown).enumerated()), id: \.offset) {
                    BusStripItem(line: $0.element, size: size)
                }
            }
            // the buses past the edge, leaving room for a time rolling over
            .mask { Rectangle().padding(.vertical, -size) }
        } else if repository.isOffline {
            note("Can’t reach the server")
        } else if isLoading {
            SkeletonText(font: .subheadline, height: 10, width: 120)
        } else {
            note("No buses approaching right now")
        }
    }

    private func note(_ text: LocalizedStringKey) -> some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .lineLimit(1)
    }
}

/// One bus of the strip: "24B 5m".
private struct BusStripItem: View {
    let line: StationLine
    let size: CGFloat

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: size * 0.2) {
            LineNumber(shortName: line.routeShortName, color: line.color, size: size)
                .contentTransition(.numericText())
            WhenText(when: line.when) { Text($0.shortMinutes) }
                .font(.system(size: size * 0.8, weight: line.when.isLive ? .semibold : .medium, design: .rounded))
                .foregroundStyle(line.when.isLive ? .primary : .secondary)
        }
        .fixedSize()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(String(localized: "Line \(line.routeShortName), \(line.when.spoken)"))
    }
}
