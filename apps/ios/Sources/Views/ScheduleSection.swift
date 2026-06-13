import SwiftUI

/// CTP-style timetable: three swipeable service-day pages (default = today),
/// each a 2-column timeline — left = departures from terminal A, right =
/// terminal B — sharing a center rail. Past departures dim; tapping a departure
/// spotlights it and brightens its column. Fed by cached `mapVM.schedule`.
struct ScheduleSection: View {
    let schedule: [PlainSchedule]
    let isLoading: Bool
    let color: Color

    @State private var dayIndex = 0
    @State private var didInit = false

    private let days = ServiceDay.allCases

    private func row(for day: ServiceDay) -> PlainSchedule? {
        schedule.first { $0.serviceDay == day.rawValue }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Schedule")
                .font(.headline)

            if isLoading, schedule.isEmpty {
                state("Loading schedule…", systemImage: "clock.arrow.circlepath")
            } else if schedule.isEmpty {
                state("Timetable not available for this line", systemImage: "clock.badge.questionmark")
            } else {
                dayHeader
                TabView(selection: $dayIndex) {
                    ForEach(Array(days.enumerated()), id: \.offset) { index, day in
                        ScheduleDayPage(row: row(for: day), day: day, color: color)
                            .tag(index)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
                .frame(height: 380)
            }
        }
        .onAppear {
            guard !didInit else { return }
            didInit = true
            let today = days.firstIndex(of: .current) ?? 0
            dayIndex = row(for: .current) != nil
                ? today
                : (days.firstIndex { row(for: $0) != nil } ?? today)
        }
    }

    private var dayHeader: some View {
        VStack(spacing: 8) {
            HStack(spacing: 0) {
                ForEach(Array(days.enumerated()), id: \.offset) { index, day in
                    Button {
                        withAnimation(.snappy) { dayIndex = index }
                    } label: {
                        Text(day.shortLabel)
                            .font(.subheadline.weight(dayIndex == index ? .semibold : .regular))
                            .foregroundStyle(dayIndex == index ? color : .secondary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 6)
                    }
                    .buttonStyle(.plain)
                }
            }
            HStack(spacing: 6) {
                ForEach(days.indices, id: \.self) { i in
                    Capsule()
                        .fill(dayIndex == i ? color : Color(.systemGray4))
                        .frame(width: dayIndex == i ? 16 : 6, height: 6)
                        .animation(.snappy, value: dayIndex)
                }
            }
        }
    }

    private func state(_ text: String, systemImage: String) -> some View {
        HStack(spacing: 8) {
            Image(systemName: systemImage)
            Text(text)
        }
        .font(.subheadline)
        .fontDesign(.default)
        .foregroundStyle(.secondary)
        .frame(maxWidth: .infinity, alignment: .center)
        .padding(.vertical, 24)
    }
}

/// One service day's 2-column timeline. Owns the spotlight selection so each
/// day page tracks its own highlighted departure.
private struct ScheduleDayPage: View {
    let row: PlainSchedule?
    let day: ServiceDay
    let color: Color

    @State private var selSide: Int? // 0 = left/in, 1 = right/out
    @State private var selRow: Int?

    private var isToday: Bool {
        day == .current
    }

    private var nowMinutes: Int {
        let c = Calendar.current.dateComponents([.hour, .minute], from: Date())
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }

    var body: some View {
        if let row {
            page(row)
        } else {
            VStack {
                Spacer()
                HStack(spacing: 8) {
                    Image(systemName: "moon.zzz")
                    Text("No service on \(day.shortLabel)")
                }
                .font(.subheadline)
                .fontDesign(.default)
                .foregroundStyle(.secondary)
                Spacer()
            }
        }
    }

    private func page(_ row: PlainSchedule) -> some View {
        let left = row.inDepartures.departures
        let right = row.outDepartures.departures
        let count = max(left.count, right.count)

        return VStack(spacing: 8) {
            terminals(row) // pinned — the start stops stay visible while scrolling
            if count == 0 {
                Text("No departures listed")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                    .fontDesign(.default)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 24)
                Spacer(minLength: 0)
            } else {
                ScrollViewReader { proxy in
                    ScrollView(showsIndicators: true) {
                        VStack(spacing: 8) {
                            ForEach(0 ..< count, id: \.self) { i in
                                timelineRow(
                                    left: i < left.count ? left[i] : nil,
                                    right: i < right.count ? right[i] : nil,
                                    rowIndex: i
                                )
                                .id(i)
                            }
                        }
                        .padding(.top, 2)
                    }
                    .onAppear {
                        if isToday, selSide == nil {
                            selectNext(left: left, right: right)
                        }
                        if let selRow {
                            proxy.scrollTo(selRow, anchor: .center)
                        }
                    }
                }
            }
        }
    }

    private func terminals(_ row: PlainSchedule) -> some View {
        HStack(alignment: .top, spacing: 8) {
            Text(row.inStopName)
                .frame(maxWidth: .infinity, alignment: .leading)
            Text(row.outStopName)
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .font(.caption.weight(.medium))
        .fontDesign(.default)
        .foregroundStyle(.secondary)
        .lineLimit(2)
        .minimumScaleFactor(0.8)
        .padding(.bottom, 4)
    }

    private func timelineRow(left: Departure?, right: Departure?, rowIndex: Int) -> some View {
        HStack(spacing: 0) {
            cell(left, side: 0, row: rowIndex)
                .frame(maxWidth: .infinity, alignment: .trailing)
            node(left, side: 0, row: rowIndex)
            Spacer().frame(width: 20)
            node(right, side: 1, row: rowIndex)
            cell(right, side: 1, row: rowIndex)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background(alignment: .center) {
            Rectangle().fill(color.opacity(0.2)).frame(width: 2)
        }
    }

    @ViewBuilder
    private func cell(_ dep: Departure?, side: Int, row: Int) -> some View {
        if let dep {
            let isSel = selSide == side && selRow == row
            Button {
                withAnimation(.snappy) {
                    if isSel { selSide = nil; selRow = nil } else { selSide = side; selRow = row }
                }
            } label: {
                Text(dep.text)
                    .font(.callout.monospacedDigit())
                    .fontWeight(isSel ? .bold : .regular)
                    .foregroundStyle(isSel ? .white : .primary)
                    .padding(.horizontal, isSel ? 10 : 6)
                    .padding(.vertical, isSel ? 5 : 3)
                    .background {
                        if isSel {
                            Capsule()
                                .fill(color)
                                .shadow(color: color.opacity(0.85), radius: 12)
                        }
                    }
                    .opacity(opacity(dep, side: side, isSel: isSel))
            }
            .buttonStyle(.plain)
        } else {
            Color.clear.frame(width: 1, height: 26)
        }
    }

    private func node(_ dep: Departure?, side: Int, row: Int) -> some View {
        let isSel = selSide == side && selRow == row
        return Circle()
            .fill(dep == nil ? Color.clear : color)
            .frame(width: isSel ? 9 : 6, height: isSel ? 9 : 6)
            .opacity(dep.map { opacity($0, side: side, isSel: isSel) } ?? 0)
            .padding(.horizontal, 6)
    }

    /// Past departures dim; when a departure is selected its column stays bright
    /// and the other column fades back (the "spotlight").
    private func opacity(_ dep: Departure, side: Int, isSel: Bool) -> Double {
        if isSel { return 1 }
        if isToday, dep.minutesOfDay < nowMinutes { return 0.35 }
        if let selSide, selSide != side { return 0.3 }
        return 1
    }

    private func selectNext(left: [Departure], right: [Departure]) {
        let nextLeft = left.firstIndex { $0.minutesOfDay >= nowMinutes }
        let nextRight = right.firstIndex { $0.minutesOfDay >= nowMinutes }
        switch (nextLeft, nextRight) {
        case let (l?, r?):
            if left[l].minutesOfDay <= right[r].minutesOfDay { selSide = 0; selRow = l } else { selSide = 1; selRow = r }
        case let (l?, nil): selSide = 0; selRow = l
        case let (nil, r?): selSide = 1; selRow = r
        case (nil, nil): break
        }
    }
}
