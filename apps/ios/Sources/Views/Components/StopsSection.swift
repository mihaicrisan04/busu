import SwiftUI

/// The stops block in the route detail — the timeline for a direction, or a
/// skeleton timeline while the bundle is still loading.
///
/// Equatable on what it shows (`Content`); the actions are left out, as in
/// `RouteSheet`.
struct StopsSection: View, Equatable {
    struct Content: Equatable {
        let stops: [PlainStopWithTime]
        let isLoading: Bool
        let color: Color
        let routeId: Int
        let vehicle: Vehicle?
        /// Minutes until `vehicle` reaches each stop ahead, by stop id.
        let stopMinutes: [Int: Int]
        let stopRoutes: [Int: [ConnectingRoute]]
    }

    let content: Content
    let onSelectRoute: (Int) -> Void
    let onSelectStop: (PlainStopWithTime) -> Void

    nonisolated static func == (lhs: StopsSection, rhs: StopsSection) -> Bool {
        lhs.content == rhs.content
    }

    var body: some View {
        rows.animation(Skeleton.crossfade, value: content.stops.isEmpty)
    }

    @ViewBuilder
    private var rows: some View {
        if !content.stops.isEmpty {
            StopsTimeline(
                color: content.color,
                routeId: content.routeId,
                stops: content.stops,
                vehicle: content.vehicle,
                stopMinutes: content.stopMinutes,
                stopRoutes: content.stopRoutes,
                onSelectRoute: onSelectRoute,
                onSelectStop: onSelectStop
            )
            // another bus of the line starts from its own position and fold
            .id(content.vehicle?.id)
        } else if content.isLoading {
            skeleton
        }
    }

    /// The rail and stops in blocks, below the real title.
    private var skeleton: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("Stops")
                .dsSectionTitle()
                .padding(.bottom, DS.Space.s)
            SkeletonRows(count: Self.skeletonCount) { index in
                StopSkeletonRow(index: index, isFirst: index == 0, isLast: index == Self.skeletonCount - 1)
            }
        }
    }

    private static let skeletonCount = 6
}

/// `StopTimelineRow`'s geometry in the skeleton tone: rail, dot, name and time.
private struct StopSkeletonRow: View {
    let index: Int
    let isFirst: Bool
    let isLast: Bool

    var body: some View {
        HStack(alignment: .top, spacing: DS.Space.card) {
            rail
            HStack(spacing: DS.Space.s) {
                SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                SkeletonText(font: .subheadline.weight(.semibold), height: 10, width: 36)
            }
            .padding(.bottom, DS.Space.m)
        }
        .frame(minHeight: StopTimelineRow.minHeight, alignment: .top)
    }

    /// One mask over the whole rail, so the translucent dot and line don't
    /// darken where they overlap.
    private var rail: some View {
        Color.skeletonFill
            .mask {
                ZStack(alignment: .top) {
                    VStack(spacing: 0) {
                        Rectangle()
                            .opacity(isFirst ? 0 : 1)
                            .frame(width: StopTimelineRow.lineWidth, height: StopTimelineRow.dotCenterY)
                        Rectangle()
                            .opacity(isLast ? 0 : 1)
                            .frame(width: StopTimelineRow.lineWidth)
                            .frame(maxHeight: .infinity)
                    }
                    Circle()
                        .frame(width: StopTimelineRow.dotSize, height: StopTimelineRow.dotSize)
                        .offset(y: StopTimelineRow.dotCenterY - StopTimelineRow.dotSize / 2)
                }
            }
            .frame(width: StopTimelineRow.dotSize)
    }
}
