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
                    group("VinereaVerdePill") {
                        item("VinereaVerdePill") {
                            VinereaVerdePillLabel().frame(maxWidth: .infinity)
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
                                stops: [],
                                isLoading: true,
                                color: sampleRoute.color,
                                routeId: sampleRoute.routeId,
                                vehicle: nil,
                                stopRoutes: [:],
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
                    group("Empty in context") {
                        item("TimetableView · no timetable") {
                            TimetableView(
                                schedule: [],
                                isLoading: false,
                                directionId: 0,
                                shortName: sampleRoute.shortName,
                                routeType: sampleRoute.routeType,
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

#endif
