import SwiftUI

/// A station's face, on the home-screen widget and on a watched station's Live
/// Activity: the station, when it was updated and an accessory (the widget's
/// refresh button), then up to three lines in columns. Shared so the app's
/// state gallery draws every state too.
struct StationColumnsBoard<Accessory: View>: View {
    let name: String
    let rows: [StationCountdown.Row]
    /// Always on the widget, on a Live Activity once it's stale.
    let updatedAt: Date?
    var tone: BrandTone = .purple
    var numberSize: CGFloat = 28
    var timeSize: CGFloat = 15
    /// The widget pins the columns to the bottom of its frame.
    var fillsHeight = false
    @ViewBuilder let accessory: Accessory

    var body: some View {
        VStack(alignment: .leading, spacing: numberSize / 3) {
            HStack(alignment: .firstTextBaseline, spacing: 6) {
                Text(verbatim: name)
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .lineLimit(1)
                Spacer(minLength: 4)
                if let updatedAt {
                    UpdatedAtText(date: updatedAt)
                }
                accessory
            }
            if fillsHeight {
                Spacer(minLength: 0)
            }
            HStack(alignment: .bottom, spacing: 12) {
                if rows.isEmpty {
                    Text(verbatim: "—")
                        .font(.system(size: numberSize, weight: .heavy, design: .rounded))
                        .foregroundStyle(.tertiary)
                }
                ForEach(rows, id: \.line) { row in
                    VStack(alignment: .leading, spacing: 2) {
                        LineNumberText(line: row.line, routeType: row.routeType, tone: tone, size: numberSize)
                        StationTimeText(row: row, tone: tone)
                            .font(.system(size: timeSize, weight: .bold, design: .rounded))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .invalidatableContent()
        }
        .frame(maxWidth: .infinity, maxHeight: fillsHeight ? .infinity : nil, alignment: .topLeading)
    }
}

extension StationColumnsBoard where Accessory == EmptyView {
    init(
        name: String,
        rows: [StationCountdown.Row],
        updatedAt: Date?,
        tone: BrandTone,
        numberSize: CGFloat = 28,
        timeSize: CGFloat = 15
    ) {
        self.init(
            name: name, rows: rows, updatedAt: updatedAt, tone: tone, numberSize: numberSize, timeSize: timeSize
        ) { EmptyView() }
    }
}

/// A line number in its line's colour.
struct LineNumberText: View {
    let line: String
    let routeType: Int
    let tone: BrandTone
    let size: CGFloat

    var body: some View {
        Text(verbatim: line)
            .font(.system(size: size, weight: .heavy, design: .rounded))
            .foregroundStyle(Color(TransitPalette.color(.forLine(routeType: routeType, shortName: line), tone: tone)))
            .lineLimit(1)
            .minimumScaleFactor(0.6)
    }
}

/// A row's time, led by a live mark while it's live. The mark leads because a
/// system countdown takes the whole width it's offered.
struct StationTimeText: View {
    let row: StationCountdown.Row
    let tone: BrandTone

    var body: some View {
        HStack(spacing: 4) {
            if row.when.isLive {
                LiveMark(line: row.line, routeType: row.routeType, tone: tone)
            }
            WhenText(when: row.when)
        }
    }
}

/// When a row's bus comes: minutes ("now" at zero), a system countdown that
/// stops at zero, "~22:58" for an aging estimate, or the scheduled time in grey,
/// with a "~" too unless it's the line's published departure.
struct WhenText: View {
    let when: StationCountdown.When
    /// Live minutes in the surface's own short form; "5 min" on the widget.
    var minutesText: (Int) -> Text = { Text($0 > 0 ? "\($0) min" : "now") }

    var body: some View {
        Group {
            switch when {
            case let .minutes(minutes):
                minutesText(minutes)
                    .contentTransition(.numericText(value: Double(minutes)))
            case let .countdown(arrival):
                countdown(to: arrival)
            case let .estimated(date):
                TimeText(CityClock.string(date), approximate: true)
            case let .scheduled(date, exact):
                TimeText(CityClock.string(date), approximate: !exact)
                    .foregroundStyle(.secondary)
            }
        }
        .monospacedDigit()
        .lineLimit(1)
        .minimumScaleFactor(0.6)
    }

    /// Rounded like `StationCountdown.minutes`: zero from 30 s before the bus is due.
    private func countdown(to arrival: Date) -> some View {
        let now = Date.now
        return Text(.currentDate, format: SystemFormatStyle.Timer(
            countingDownIn: now ..< max(now, arrival.addingTimeInterval(30)),
            showsHours: false,
            maxFieldCount: 1,
            maxPrecision: .seconds(60)
        ))
        .contentTransition(.numericText())
    }
}

/// When a bus comes, as a clock time or minutes: "~22:58" or "~5" when it's
/// only roughly then, which VoiceOver reads as "about 22:58".
struct TimeText: View {
    let time: String
    let approximate: Bool

    init(_ time: String, approximate: Bool) {
        self.time = time
        self.approximate = approximate
    }

    var body: some View {
        if approximate {
            Text(verbatim: "~\(time)")
                .accessibilityLabel(Text("about \(time)"))
        } else {
            Text(verbatim: time)
        }
    }
}

/// "Updated at 22:51"
struct UpdatedAtText: View {
    let date: Date

    var body: some View {
        Text("Updated at \(CityClock.string(date))")
            .font(.system(size: 11, weight: .bold, design: .rounded))
            .foregroundStyle(.secondary)
            .lineLimit(1)
    }
}

/// The small radio-waves glyph after a live time, in the line's colour.
struct LiveMark: View {
    let line: String
    let routeType: Int
    var tone: BrandTone = .purple

    var body: some View {
        Image(systemName: "dot.radiowaves.up.forward")
            .font(.system(size: 10, weight: .heavy))
            .foregroundStyle(Color(TransitPalette.color(.forLine(routeType: routeType, shortName: line), tone: tone)))
            .accessibilityLabel("Live")
    }
}

/// The station widget's refresh button face.
struct StationRefreshGlyph: View {
    var body: some View {
        Image(systemName: "arrow.clockwise")
            .font(.system(size: 12, weight: .heavy, design: .rounded))
            .foregroundStyle(.secondary)
    }
}
