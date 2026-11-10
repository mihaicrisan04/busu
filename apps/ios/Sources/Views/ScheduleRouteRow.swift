import SwiftUI

/// Transit-style line row: the line number is **pinned** (same on both
/// directions) while the direction-specific content — → destination, boarding
/// stop, and minutes-until-next — pages horizontally beneath it. The minutes
/// fade continuously with the scroll so they're gone before sliding under the
/// pinned number. Tapping anywhere in the row opens the line.
struct ScheduleRouteRow: View {
    let route: Route
    let summary: RouteScheduleSummary?
    let isLoaded: Bool
    /// Opens the line on the given directionId (the row's current page).
    let onSelect: (Int) -> Void
    /// Set on the first row of the board when it should hint; each new value
    /// nudges the pager so the second direction peeks in, hinting that the row
    /// swipes.
    var peekTrigger: Int?

    @State private var page: Int? = 0
    /// Fractional page position (0 = first page centered, 1 = second), tracked
    /// live so the minutes fade across the whole drag, not just at the edge.
    @State private var scrollProgress: CGFloat = 0
    @State private var pagerWidth: CGFloat = 0
    @State private var peekOffset: CGFloat = 0
    /// The trigger already played, so scrolling the row back into view doesn't
    /// nudge it again within the same visit.
    @State private var peekedTrigger: Int?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    /// Set by the first swipe on any row; the board stops hinting after that.
    @AppStorage("schedules.carouselDiscovered") private var carouselDiscovered = false

    private var directions: [DirectionSchedule] {
        summary?.directions ?? []
    }

    /// The directionId behind the current page (directions may be filtered to the
    /// ones running today, so the page index isn't the directionId).
    private var currentDirectionId: Int {
        let index = page ?? 0
        return directions.indices.contains(index) ? directions[index].directionId : 0
    }

    var body: some View {
        content
            .animation(Skeleton.crossfade, value: isLoaded)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, DS.Space.l)
            .background(route.color.opacity(0.08))
            .overlay(alignment: .top) {
                if directions.count > 1 {
                    dots.padding(.top, 6)
                }
            }
            // tap anywhere in the row opens detail; horizontal drags still page
            .contentShape(.rect)
            .onTapGesture { onSelect(currentDirectionId) }
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isButton)
            .accessibilityLabel("Line \(route.shortName)")
            .accessibilityIdentifier("schedule_row_\(route.shortName)")
    }

    /// Horizontal inset lives *inside* each page so adjacent pages keep a gutter
    /// (the left page's minutes never touch the right page's title mid-swipe).
    @ViewBuilder
    private var content: some View {
        if !isLoaded {
            ScheduleRowSkeleton.Page(index: route.routeId) { numberText }
                .padding(.horizontal)
        } else if directions.isEmpty {
            noSchedule.padding(.horizontal)
        } else if directions.count == 1 {
            page(directions[0]).padding(.horizontal)
        } else {
            pager
        }
    }

    private var pager: some View {
        ScrollView(.horizontal) {
            HStack(spacing: 0) {
                ForEach(Array(directions.enumerated()), id: \.offset) { index, dir in
                    page(dir, numberHidden: true, minutesOpacity: minutesOpacity(for: index))
                        .padding(.horizontal)
                        .containerRelativeFrame(.horizontal)
                        // taps over the scroll area also open detail (drag pages)
                        .contentShape(.rect)
                        .onTapGesture { onSelect(currentDirectionId) }
                        .id(index)
                }
            }
            .scrollTargetLayout()
        }
        .scrollTargetBehavior(.paging)
        .scrollPosition(id: $page)
        .scrollIndicators(.hidden)
        .onScrollGeometryChange(for: CGFloat.self) { geo in
            geo.containerSize.width > 0 ? geo.contentOffset.x / geo.containerSize.width : 0
        } action: { _, value in
            scrollProgress = value
        }
        .onScrollPhaseChange { _, phase in
            if phase == .interacting {
                carouselDiscovered = true
            }
        }
        // the hint moves the pager as one piece; unclipped, the next page's
        // start shows as it slides in (it otherwise sits past the screen edge)
        .scrollClipDisabled()
        .offset(x: -peekOffset)
        .onGeometryChange(for: CGFloat.self, of: { $0.size.width }) { pagerWidth = $0 }
        // waits for the summary too: the pager only exists once both directions load
        .task(id: "\(peekTrigger ?? -1)-\(directions.count)") { await peek() }
        // subtle tick when the row settles on the other direction
        .sensoryFeedback(.selection, trigger: page)
        // the pinned number sits above the paging content (which slides beneath)
        .overlay(alignment: .topLeading) {
            numberText
                .padding(.horizontal)
                .allowsHitTesting(false)
        }
    }

    /// A one-off nudge, about an eighth of a page and back with a spring.
    private func peek() async {
        guard let peekTrigger, peekTrigger != peekedTrigger, page == 0, !reduceMotion else { return }
        try? await Task.sleep(for: .milliseconds(600))
        guard !Task.isCancelled else { return }
        peekedTrigger = peekTrigger
        withAnimation(.smooth(duration: 0.25)) { peekOffset = pagerWidth * 0.12 }
        try? await Task.sleep(for: .milliseconds(250))
        withAnimation(.spring(duration: 0.55, bounce: 0.45)) { peekOffset = 0 }
    }

    /// Linear fade with scroll distance: full when this page is centered, gone by
    /// the time it's one page away — so fading is underway from the first drag.
    private func minutesOpacity(for index: Int) -> Double {
        Double(1 - min(abs(scrollProgress - CGFloat(index)), 1))
    }

    private func page(
        _ dir: DirectionSchedule,
        numberHidden: Bool = false,
        minutesOpacity: Double = 1
    ) -> some View {
        HStack(alignment: .center, spacing: DS.Space.m) {
            VStack(alignment: .leading, spacing: 3) {
                // invisible placeholder reserves the number's space; the real one
                // is pinned as an overlay so it stays put while pages slide.
                numberText.opacity(numberHidden ? 0 : 1)
                Text("departs from")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(.secondary)
                // the boarding (first) stop — a stop pin, not the direction arrow
                HStack(spacing: 5) {
                    Image(systemName: "smallcircle.filled.circle.fill")
                        .font(.subheadline)
                    Text(dir.boardStop)
                        .font(.title3.weight(.bold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.85)
                }
                .foregroundStyle(route.color)
            }
            Spacer(minLength: DS.Space.s)
            minutes(dir)
                .opacity(minutesOpacity)
        }
    }

    private var numberText: some View {
        LineNumber(shortName: route.shortName, color: route.color)
    }

    private func minutes(_ dir: DirectionSchedule) -> some View {
        TimelineView(.everyMinute) { context in
            let nowMin = context.date.minutesOfDay
            if let next = dir.next(after: nowMin) {
                countdown(max(next.minutesOfDay - nowMin, 0))
            } else {
                noMore
            }
        }
        .fixedSize()
    }

    private func countdown(_ m: Int) -> some View {
        let parts = Countdown.parts(m)
        return VStack(alignment: .trailing, spacing: -2) {
            Text(parts.value)
                .font(.system(size: 40, weight: .heavy, design: .rounded))
                .foregroundStyle(route.color)
                .contentTransition(.numericText(value: Double(m)))
            if let unit = parts.unit {
                Text(unit)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(route.color.opacity(0.7))
            }
        }
        .monospacedDigit()
        .animation(DS.Motion.snappy, value: m)
    }

    private var noMore: some View {
        VStack(alignment: .trailing, spacing: -2) {
            Text("—")
                .font(.system(size: 40, weight: .heavy, design: .rounded))
                .foregroundStyle(.secondary)
            Text("no more today")
                .font(.caption.weight(.medium))
                .foregroundStyle(.secondary)
        }
    }

    private var dots: some View {
        HStack(spacing: 5) {
            ForEach(directions.indices, id: \.self) { i in
                Circle()
                    .fill((page ?? 0) == i ? route.color : route.color.opacity(0.3))
                    .frame(width: 5, height: 5)
            }
        }
    }

    private var noSchedule: some View {
        HStack(alignment: .center, spacing: DS.Space.m) {
            VStack(alignment: .leading, spacing: 3) {
                numberText
                Text(route.longName)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            Spacer()
            Text("No timetable\ntoday")
                .font(.caption.weight(.medium))
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.trailing)
        }
    }
}

/// A board row before its line is known: a loaded row's geometry, in blocks only.
struct ScheduleRowSkeleton: View {
    let index: Int

    var body: some View {
        Page(index: index) { SkeletonLineNumber(size: 34, index: index) }
            .padding(.horizontal)
            .padding(.vertical, DS.Space.l)
    }

    /// A direction page's layout with blocks for the boarding stop and
    /// countdown — under a real number while the line's timetable loads, or a
    /// block before the line itself is known.
    struct Page<Number: View>: View {
        let index: Int
        @ViewBuilder let number: Number

        var body: some View {
            HStack(alignment: .center, spacing: DS.Space.m) {
                VStack(alignment: .leading, spacing: 3) {
                    number
                    SkeletonText(font: .caption.weight(.medium), height: 8, width: 64)
                    SkeletonText(font: .title3.weight(.bold), height: 12, fraction: Skeleton.width(index))
                }
                Spacer(minLength: DS.Space.s)
                VStack(alignment: .trailing, spacing: -2) {
                    SkeletonText(
                        font: LineNumber.font(size: 40),
                        height: 26,
                        width: index % 3 == 1 ? 26 : 40,
                        cornerRadius: 8
                    )
                    SkeletonText(font: .caption.weight(.medium), height: 8, width: 24)
                }
            }
            .accessibilityHidden(true)
        }
    }
}
