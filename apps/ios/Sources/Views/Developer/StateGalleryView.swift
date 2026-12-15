#if DEBUG

    import SwiftUI

    /// Every loading, empty, night, offline and app gate state on one page,
    /// static, built from the real components and copy. Each item is captioned
    /// with the name to quote in feedback.
    struct StateGalleryView: View {
        @Environment(\.colorScheme) private var systemScheme
        @State private var scheme: ColorScheme?
        @State private var language = "en"

        private let sampleDeparture = Departure("05:12")
        private let sampleUntil = Date.now.addingTimeInterval(90 * 60)
        private let sampleMaintenance = AppStatus.Message(
            ro: "Mut serverul pe o mașină nouă. Autobuzele live revin imediat după.",
            en: "Moving the server to a new machine. Live buses are back right after."
        )
        private let sampleRoute = Route(routeId: 25, shortName: "25", longName: "Bucium – Piața Mihai Viteazu", routeType: 3)

        private let sampleDirections = [
            TimetableDirection(id: 0, origin: "Bucium", destination: "P-ța Mihai Viteazu"),
            TimetableDirection(id: 1, origin: "P-ța Mihai Viteazu", destination: "Bucium")
        ]

        /// Today's timetable for the sample line, a bus every 12 minutes from
        /// each end, decoded the way the backend's rows are.
        private var sampleSchedule: [PlainSchedule] {
            func times(from start: Int) -> [String] {
                WidgetSamples.departures(from: start, to: 23 * 60 + 1, every: 12)
            }
            let row: [String: Any] = [
                "_id": "25_\(ServiceDay.current.rawValue)",
                "routeShortName": sampleRoute.shortName,
                "serviceDay": ServiceDay.current.rawValue,
                "routeLongName": sampleRoute.longName,
                "serviceName": "",
                "serviceStart": "01.11.2026",
                "inStopName": "Bucium",
                "outStopName": "P-ța Mihai Viteazu",
                "inDepartures": times(from: 5 * 60),
                "outDepartures": times(from: 5 * 60 + 25)
            ]
            let data = (try? JSONSerialization.data(withJSONObject: [row])) ?? Data()
            return (try? JSONDecoder().decode([PlainSchedule].self, from: data)) ?? []
        }

        private func timetable(_ schedule: [PlainSchedule], isLoading: Bool, directions: [TimetableDirection]) -> some View {
            TimetableView(
                schedule: schedule,
                isLoading: isLoading,
                directionId: 0,
                directions: directions,
                shortName: sampleRoute.shortName,
                color: sampleRoute.color,
                day: .constant(.current),
                isFavorite: false,
                onToggleFavorite: {}
            )
        }

        private var states: [(name: String, view: StatusView)] {
            [
                ("offline", .offline {}),
                ("asleep", .asleep(firstDeparture: sampleDeparture)),
                ("noArrivals", .noArrivals),
                ("noMatch", .noMatch("99")),
                ("noStation", .noStation("Cipa")),
                ("noFavorites", .noFavorites),
                ("noTimetable", .noTimetable),
                ("dayOff", .dayOff(line: sampleRoute.shortName, day: .sunday, runsOn: [.weekday, .saturday]) { _ in }),
                ("noDepartures", .noDepartures)
            ]
        }

        var body: some View {
            ScrollView {
                VStack(alignment: .leading, spacing: DS.Space.xl) {
                    group("StatusView") {
                        ForEach(states, id: \.name) { state in
                            item("StatusView.\(state.name) · regular") {
                                state.view.style(.regular)
                            }
                            item("StatusView.\(state.name) · compact") {
                                state.view.style(.compact).padding(.horizontal)
                            }
                        }
                    }
                    group("AppGateView") {
                        item("AppGateView · update required") { gate(.updateRequired) }
                        item("AppGateView · maintenance, message and ETA") {
                            gate(.maintenance(message: sampleMaintenance.text(for: language), until: sampleUntil))
                        }
                        item("AppGateView · maintenance, generic") { gate(.maintenance(message: nil, until: nil)) }
                    }
                    group("LiveStatusPill") {
                        item("LiveStatusPill · loading") { pill(.loading) }
                        item("LiveStatusPill · asleep, first bus known") { pill(.asleep, sampleDeparture) }
                        item("LiveStatusPill · asleep") { pill(.asleep) }
                        item("LiveStatusPill · offline") { pill(.offline) }
                    }
                    group("Announcement pills") {
                        item("VinereaVerdePill") {
                            VinereaVerdePillLabel().frame(maxWidth: .infinity)
                        }
                        item("LockScreenPill · a station just opened") {
                            LockScreenPillLabel(stationName: "Academia de Muzica") {}
                                .frame(maxWidth: .infinity)
                        }
                    }
                    group("Skeletons") {
                        item("ScheduleRowsSkeleton · Schedules") {
                            VStack(spacing: 0) { ScheduleRowsSkeleton(count: 3) }
                        }
                        item("ArrivalRowsSkeleton · station sheet") {
                            VStack(spacing: 0) { ArrivalRowsSkeleton() }.padding(.horizontal)
                        }
                        item("StopsSection · loading") {
                            StopsSection(
                                content: StopsSection.Content(
                                    stops: [],
                                    isLoading: true,
                                    color: sampleRoute.color,
                                    routeId: sampleRoute.routeId,
                                    vehicle: nil,
                                    stopMinutes: [:],
                                    stopRoutes: [:]
                                ),
                                onSelectRoute: { _ in },
                                onSelectStop: { _ in }
                            )
                            .padding(.horizontal)
                        }
                        item("LineCardsSkeleton · Search") {
                            VStack(spacing: DS.Space.s) { LineCardsSkeleton(count: 3) }
                                .padding(.horizontal)
                        }
                    }
                    group("Stops timeline") {
                        item("StopsTimeline · plain route") { stopsTimeline(bus: nil) }
                        item("StopsTimeline · bus between stops, 3 passed folded") { stopsTimeline(bus: 3.5) }
                        item("StopsTimeline · bus at a stop") { stopsTimeline(bus: 4) }
                        item("StopsTimeline · one stop passed") { stopsTimeline(bus: 1.5) }
                        item("StopsTimeline · moving bus") { MovingBusTimeline(timeline: stopsTimeline) }
                    }
                    group("Timetable") {
                        item("TimetableView · loading, two directions") {
                            timetable([], isLoading: true, directions: sampleDirections)
                        }
                        item("DepartureWheelSkeleton · one direction (live bus)") {
                            DepartureWheelSkeleton(columns: 1).padding(.horizontal)
                        }
                        item("TimetableView · today") {
                            timetable(sampleSchedule, isLoading: false, directions: sampleDirections)
                        }
                    }
                    group("Stations") {
                        item("StationRowsSkeleton · station search") {
                            VStack(spacing: DS.Space.s) { StationRowsSkeleton() }
                                .padding(.horizontal)
                        }
                        item("FavoriteStationRow · loading") {
                            VStack(spacing: 0) {
                                FavoriteStationRow(
                                    station: FavoriteStation(stopId: 0, name: "P-ța Mihai Viteazu"),
                                    model: StopArrivalsModel()
                                ) {}
                                Divider()
                            }
                        }
                    }
                    group("Station widget") {
                        item("StationWidget · fresh: minutes with a live mark") { stationWidget(seenMinutesAgo: 0) }
                        item("StationWidget · aging: estimated clock times") { stationWidget(seenMinutesAgo: 5) }
                        item("StationWidget · stale: timetable, ~ estimated, plain at the first stop") {
                            stationWidget(seenMinutesAgo: 12)
                        }
                        item("StationWidget · nothing coming") {
                            widgetFrame { StationColumnsBoard(name: "Unirii", rows: [], updatedAt: .now, fillsHeight: true) { StationRefreshGlyph() } }
                        }
                        item("StationWidget · small, fresh") { smallStationWidget(seenMinutesAgo: 0) }
                        item("StationWidget · small, stale") { smallStationWidget(seenMinutesAgo: 12) }
                        item("StationWidget · small, nothing coming") {
                            smallWidgetFrame {
                                StationStackBoard(name: "Unirii", rows: [], updatedAt: .now) { StationRefreshGlyph() }
                            }
                        }
                        item("StationWidget · large: destinations and the buses after") { largeStationWidget }
                    }
                    group("Station sheet header") {
                        item("SheetHeader · starred, on the Lock Screen") {
                            stationHeader("Sora", back: false)
                        }
                        item("SheetHeader · back and a long name") {
                            stationHeader("Piața Mihai Viteazu", back: true)
                        }
                    }
                    group("Live Activities") {
                        item("StationWatch · lock screen, live") { lockScreen { stationWatch(isStale: false) } }
                        item("StationWatch · lock screen, stale") { lockScreen { stationWatch(isStale: true) } }
                        item("StationWatch · lock screen, timetable: ~ estimated, plain at the first stop") {
                            lockScreen { stationWatchTimetable }
                        }
                        item("Follow · lock screen, live") { lockScreen { follow(isStale: false) } }
                        item("Follow · lock screen, stale") { lockScreen { follow(isStale: true) } }
                    }
                    group("Busu+ paywall") {
                        ForEach(PlusOffer.offers(from: PlusProduct.placeholders)) { offer in
                            item("PlusPlanCard · \(offer.plan.rawValue)") {
                                PlusPlanCard(offer: offer, status: .ready) {}
                                    .padding(.horizontal)
                            }
                        }
                        item("PlusPlanCard · purchasing") {
                            PlusPlanCard(offer: PlusOffer.offers(from: PlusProduct.placeholders)[0], status: .purchasing) {}
                                .padding(.horizontal)
                        }
                        item("StationWidgetPreview · medium, Piața Mihai Viteazu") {
                            StationWidgetPreview(station: .mihaiViteazu)
                                .frame(maxWidth: .infinity)
                        }
                        item("StationWidgetPreview · large, Unirii") {
                            StationWidgetPreview(size: .large)
                                .frame(maxWidth: .infinity)
                        }
                        ForEach(PlusHeroSlide.allCases) { slide in
                            item("PlusHeroArt · \(slide)") {
                                FlatHeroArt(slide: slide)
                                    .background(PlusPalette.hero)
                            }
                        }
                    }
                    group("Empty in context") {
                        item("TimetableView · no timetable") {
                            TimetableView(
                                schedule: [],
                                isLoading: false,
                                directionId: 0,
                                directions: [],
                                shortName: sampleRoute.shortName,
                                color: sampleRoute.color,
                                day: .constant(.current),
                                isFavorite: false,
                                onToggleFavorite: {}
                            )
                        }
                        item("ScheduleRouteRow · no timetable today") {
                            ScheduleRouteRow(route: sampleRoute, summary: nil, isLoaded: true, onSelect: { _ in })
                        }
                        item("Favorites · no-favourites hint") {
                            VStack(alignment: .leading, spacing: DS.Space.s) {
                                ListSectionHeader(title: "Favorites")
                                StatusView.noFavorites
                            }
                            .padding(.horizontal)
                        }
                    }
                }
                .padding(.vertical, DS.Space.l)
            }
            .background(Color(.systemGroupedBackground))
            .environment(\.colorScheme, scheme ?? systemScheme)
            .environment(\.locale, Locale(identifier: language))
            .navigationTitle(Text(verbatim: "State gallery"))
            .navigationBarTitleDisplayMode(.inline)
            .safeAreaInset(edge: .top, spacing: 0) { controls }
        }

        private var controls: some View {
            HStack(spacing: DS.Space.m) {
                Picker(selection: $scheme) {
                    Text(verbatim: "System").tag(ColorScheme?.none)
                    Text(verbatim: "Light").tag(ColorScheme?.some(.light))
                    Text(verbatim: "Dark").tag(ColorScheme?.some(.dark))
                } label: {
                    Text(verbatim: "Theme")
                }
                Picker(selection: $language) {
                    Text(verbatim: "EN").tag("en")
                    Text(verbatim: "RO").tag("ro")
                } label: {
                    Text(verbatim: "Language")
                }
                .frame(width: 96)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)
            .padding(.vertical, DS.Space.s)
            .background(.bar)
        }

        private static let sampleStopNames = [
            "Bucium", "Grigore Alexandrescu", "Cluj Arena", "Sala Sporturilor", "Piața Mihai Viteazu",
            "Memorandumului", "Piața Unirii", "Clinicilor"
        ]

        /// A bus of line 25 on a straight run of stops two minutes apart; `bus` is its
        /// position in stops from the first (3.5 is halfway from the 4th to the 5th).
        private func stopsTimeline(bus: Double?) -> some View {
            let stops = Self.sampleStopNames.enumerated().map { index, name in
                PlainStopWithTime(
                    _id: "sample-\(index)", stopId: index, stopName: name, stopDesc: nil,
                    stopLat: 46.75 + Double(index) * 0.004, stopLon: 23.6,
                    locationType: nil, stopCode: nil,
                    arrivalTime: String(format: "22:%02d", 10 + index * 2), sequence: index
                )
            }
            let vehicle = bus.flatMap { position -> Vehicle? in
                let json = """
                {"_id":"sample-25","label":null,"latitude":\(46.75 + position * 0.004),"longitude":23.6,"timestamp":null,
                 "speed":null,"routeId":25,"tripId":null,"routeShortName":"25","routeColor":null,"routeType":3,
                 "wheelchairAccessible":null,"bikeAccessible":null}
                """
                return try? JSONDecoder().decode(Vehicle.self, from: Data(json.utf8))
            }
            let connections = [
                ConnectingRoute(routeId: 35, routeShortName: "35", routeType: 3),
                ConnectingRoute(routeId: 101, routeShortName: "101", routeType: 3)
            ]
            return StopsTimeline(
                color: sampleRoute.color,
                routeId: sampleRoute.routeId,
                stops: stops,
                vehicle: vehicle,
                stopMinutes: [:],
                stopRoutes: [4: connections],
                onSelectRoute: { _ in },
                onSelectStop: { _ in }
            )
            .padding(.horizontal)
        }

        /// `stopsTimeline` with buttons that move its bus a quarter of a stop.
        private struct MovingBusTimeline<Timeline: View>: View {
            let timeline: (Double?) -> Timeline

            @State private var position = 0.0

            var body: some View {
                VStack(alignment: .leading, spacing: DS.Space.s) {
                    HStack {
                        Button("Bus back") { position = max(position - 0.25, 0) }
                        Button("Bus forward") { position += 0.25 }
                        Text(verbatim: position.formatted())
                            .monospacedDigit()
                            .foregroundStyle(.secondary)
                    }
                    .buttonStyle(.bordered)
                    .padding(.horizontal)
                    timeline(position)
                }
            }
        }

        private func group(_ title: String, @ViewBuilder content: () -> some View) -> some View {
            VStack(alignment: .leading, spacing: DS.Space.l) {
                Text(verbatim: title)
                    .font(.title3.bold())
                    .padding(.horizontal)
                content()
            }
        }

        private func item(_ name: String, @ViewBuilder content: () -> some View) -> some View {
            VStack(alignment: .leading, spacing: DS.Space.s) {
                Text(verbatim: name)
                    .font(.caption.monospaced())
                    .foregroundStyle(.secondary)
                    .padding(.horizontal)
                content()
            }
        }

        /// The widget's rows from the real overlay rules: buses seen this many
        /// minutes ago, over a timetable where 101 starts at this station.
        private func stationWidget(seenMinutesAgo: Double) -> some View {
            let (rows, seenAt) = stationRows(seenMinutesAgo: seenMinutesAgo)
            return widgetFrame {
                StationColumnsBoard(name: "Unirii", rows: rows, updatedAt: seenAt, fillsHeight: true) {
                    StationRefreshGlyph()
                }
            }
        }

        /// The small widget over the same feed, under a station name too long to fit.
        private func smallStationWidget(seenMinutesAgo: Double) -> some View {
            let (rows, seenAt) = stationRows(seenMinutesAgo: seenMinutesAgo)
            return smallWidgetFrame {
                StationStackBoard(name: "Memorandumului Nord", rows: Array(rows.prefix(2)), updatedAt: seenAt) {
                    StationRefreshGlyph()
                }
            }
        }

        private func stationRows(seenMinutesAgo: Double) -> ([StationCountdown.Row], Date) {
            let now = Date.now
            let seenAt = now.addingTimeInterval(-seenMinutesAgo * 60)
            let live: [StationCountdown.Arrival] = [
                .init(line: "25", routeType: 3, arrival: seenAt.addingTimeInterval(8 * 60), seenAt: seenAt),
                .init(line: "35", routeType: 3, arrival: seenAt.addingTimeInterval(13 * 60), seenAt: seenAt)
            ]
            let scheduled: [StationCountdown.Pass] = [
                .init(line: "25", routeType: 3, at: now.addingTimeInterval(4 * 60), exact: false),
                .init(line: "35", routeType: 3, at: now.addingTimeInterval(11 * 60), exact: false),
                .init(line: "101", routeType: 0, at: now.addingTimeInterval(9 * 60), exact: true)
            ]
            return (StationCountdown.rows(live: live, scheduled: scheduled, at: now), seenAt)
        }

        /// The large widget over a fresh feed: live lines, then the timetable's,
        /// each with the two buses after its next.
        private var largeStationWidget: some View {
            let now = Date.now
            let minutes = { (minutes: Double) in now.addingTimeInterval(minutes * 60) }
            let live: [StationCountdown.Arrival] = [
                .init(line: "25", routeType: 3, arrival: minutes(1), seenAt: now, headsign: "Disp. Clăbucet"),
                .init(line: "25", routeType: 3, arrival: minutes(8), seenAt: now, headsign: "Disp. Clăbucet"),
                .init(line: "24B", routeType: 3, arrival: minutes(5), seenAt: now, headsign: "VIVO Sosire"),
                .init(line: "9", routeType: 3, arrival: minutes(3), seenAt: now, headsign: "Disp. Bucium")
            ]
            let scheduled: [StationCountdown.Pass] = [15, 23, 30].map {
                .init(line: "25", routeType: 3, at: minutes($0), exact: false, headsign: "Disp. Clăbucet")
            } + [11, 26, 41].map {
                .init(line: "30", routeType: 3, at: minutes($0), exact: false, headsign: "Disp. Grigorescu")
            } + [6, 18].map {
                .init(line: "101", routeType: 0, at: minutes($0), exact: true, headsign: "Piața Unirii")
            }
            return StationRowsBoard(
                name: "Memorandumului Nord",
                rows: StationCountdown.rows(live: live, scheduled: scheduled, at: now, limit: 7),
                updatedAt: now
            ) {
                StationRefreshGlyph()
            }
            .widgetCard(width: 338, height: 354)
            .frame(maxWidth: .infinity)
        }

        /// The station sheet's header at an iPhone 13's width.
        private func stationHeader(_ name: String, back: Bool) -> some View {
            SheetHeader(scrolled: false) {
                HeaderBackButton(action: back ? {} : nil)
            } title: {
                StationTitle(name: name, isFavorite: true, isOnLockScreen: true)
            } trailing: {
                HeaderGlassButton(systemImage: "ellipsis") {}
                HeaderCloseButton {}
            }
            .frame(width: 390)
            .frame(maxWidth: .infinity)
        }

        /// A medium widget's size and margins on a 6.3" iPhone.
        private func widgetFrame(@ViewBuilder content: () -> some View) -> some View {
            content()
                .widgetCard(width: 338, height: 158)
                .frame(maxWidth: .infinity)
        }

        private func smallWidgetFrame(@ViewBuilder content: () -> some View) -> some View {
            content()
                .widgetCard(width: 158, height: 158)
                .frame(maxWidth: .infinity)
        }

        /// Roughly the lock screen's banner: a dark material card.
        private func lockScreen(@ViewBuilder content: () -> some View) -> some View {
            content()
                .background(.ultraThinMaterial, in: .rect(cornerRadius: 24))
                .environment(\.colorScheme, .dark)
                .padding(.horizontal)
        }

        private func stationWatch(isStale: Bool) -> some View {
            let now = Date.now
            let state = StationWatchAttributes.ContentState(rows: [
                .init(line: "25", routeType: 3, arrivesAt: UnixTime(now.addingTimeInterval(4 * 60)), source: .live),
                .init(line: "35", routeType: 3, arrivesAt: UnixTime(now.addingTimeInterval(7 * 60)), source: .estimated),
                .init(line: "101", routeType: 0, arrivesAt: UnixTime(now.addingTimeInterval(9 * 60)), source: .scheduled, exact: false)
            ], updatedAt: UnixTime(now.addingTimeInterval(isStale ? -4 * 60 : 0)))
            return stationWatchBoard(state, isStale: isStale)
        }

        /// No bus out: two passes worked out from their terminals, and 101's
        /// published departure, since it starts here.
        private var stationWatchTimetable: some View {
            let now = Date.now
            let pass = { (line: String, routeType: Int, minutes: Double, exact: Bool) in
                StationWatchAttributes.ContentState.Row(
                    line: line, routeType: routeType, arrivesAt: UnixTime(now.addingTimeInterval(minutes * 60)),
                    source: .scheduled, exact: exact
                )
            }
            let state = StationWatchAttributes.ContentState(
                rows: [pass("25", 3, 4, false), pass("101", 0, 9, true), pass("35", 3, 11, false)],
                updatedAt: UnixTime(now)
            )
            return stationWatchBoard(state, isStale: false)
        }

        private func stationWatchBoard(_ state: StationWatchAttributes.ContentState, isStale: Bool) -> some View {
            let attributes = StationWatchAttributes(stopId: 155, stopName: "Unirii", tone: .purple, startedAt: .now)
            return StationWatchBoard(attributes: attributes, state: state, isStale: isStale)
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
        }

        private func follow(isStale: Bool) -> some View {
            let now = Date.now
            let attributes = FollowAttributes(
                line: "25", routeType: 3, tone: .purple, headsign: "Bucium", stopId: 155,
                stopName: "Unirii", vehicleId: "0", startedAt: .now
            )
            let state = FollowAttributes.ContentState(
                arrivesAt: UnixTime(now.addingTimeInterval(6 * 60)),
                atStation: false,
                updatedAt: UnixTime(now.addingTimeInterval(isStale ? -4 * 60 : 0))
            )
            return FollowLockScreen(attributes: attributes, state: state, isStale: isStale)
        }

        private func gate(_ screen: AppGateScreen) -> some View {
            AppGateView(screen: screen, onUpdate: {}, onRetry: {})
                .frame(height: 560)
                .clipShape(.rect(cornerRadius: DS.Radii.card))
                .overlay(RoundedRectangle(cornerRadius: DS.Radii.card).strokeBorder(Color.cardBorder))
                .padding(.horizontal)
        }

        private func pill(_ status: LiveStatus, _ firstDeparture: Departure? = nil) -> some View {
            LiveStatusPillLabel(status: status, firstDeparture: firstDeparture)
                .frame(maxWidth: .infinity)
        }
    }

    /// The hero art as the paywall shows it: drawn once into a bitmap when it
    /// appears, so its minutes hold still like the paywall's instead of
    /// counting down, and fitted to the screen's width.
    private struct FlatHeroArt: View {
        let slide: PlusHeroSlide
        @State private var image: Image?
        @Environment(\.colorScheme) private var colorScheme
        @Environment(\.locale) private var locale
        @Environment(\.displayScale) private var displayScale

        var body: some View {
            Color.clear
                .aspectRatio(PlusHeroArt.size.width / PlusHeroArt.size.height, contentMode: .fit)
                .overlay { image?.resizable() }
                .task(id: [colorScheme == .dark ? "dark" : "light", locale.identifier]) {
                    image = PlusHeroArt.flattened(slide, scale: displayScale, colorScheme: colorScheme, locale: locale)
                }
        }
    }

#endif
