import SwiftUI

/// Item 4: line 25 opened from one of its trolleybuses, its sheet over the
/// map: the header, the day switcher and the weekday drum resting on the 9:44.
/// On the beat the 9:44 leaves and the drum rolls on to the 9:50.
struct TimetableSlice: View {
    let beat: Bool

    /// The line's shade, in today's tone (green on Fridays), like the route sheet's.
    private var color: Color {
        Color.forLine(routeType: WhatsNewSamples.timetableMode.rawValue, shortName: WhatsNewSamples.timetableLine)
    }

    var body: some View {
        MapSheetSlice(
            centring: WhatsNewSamples.stationCoordinate, at: CGPoint(x: 188, y: 8),
            sheet: CGRect(x: 12, y: 16, width: 352, height: 320)
        ) {
            VStack(spacing: DS.Space.s) {
                header
                VStack(spacing: DS.Space.l) {
                    Picker("Service day", selection: .constant(ServiceDay.weekday)) {
                        ForEach(ServiceDay.allCases) { day in
                            Text(day.shortLabel).tag(day)
                        }
                    }
                    .pickerStyle(.segmented)
                    DepartureDrums(
                        columns: [WhatsNewSamples.timetableColumn(beat: beat)],
                        day: .weekday,
                        dimBefore: WhatsNewSamples.timetableNow(beat: beat),
                        isOff: false,
                        selected: WhatsNewSamples.timetableDirection.id,
                        jump: .spring,
                        color: color,
                        onSelect: { _ in },
                        onFlick: { _, _ in },
                        onAdjust: { _, _ in }
                    )
                }
                .padding(.horizontal)
            }
        }
    }

    /// The line sheet's pinned header: badge, "Clăbucet to Bucium", close.
    private var header: some View {
        let direction = WhatsNewSamples.timetableDirection
        return SheetHeader(scrolled: false) {
            LineNumber(shortName: WhatsNewSamples.timetableLine, color: color, size: 28)
                .fixedSize()
        } title: {
            let joiner = Text(" ") + Text("to").fontWeight(.regular) + Text(" ")
            (Text(direction.origin) + joiner + Text(direction.destination))
                .foregroundStyle(color)
                .frame(maxWidth: .infinity, alignment: .leading)
        } trailing: {
            HeaderCloseButton {}
        }
        .overlay(alignment: .top) {
            SheetGrabber()
                .padding(.top, 6)
        }
    }
}
