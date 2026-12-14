#if DEBUG

    import SwiftUI

    /// Settings → Developer: the Debug tools and every state override, pushed
    /// from a single row so Settings itself stays the shipping page.
    struct DeveloperSettingsView: View {
        /// Closes the whole Settings sheet, not just this page.
        let dismissSettings: () -> Void

        @AppStorage(OnboardingView.completedKey) private var onboarded = false

        var body: some View {
            List {
                debugSection
                developerSection
            }
            .listStyle(.grouped)
            .scrollContentBackground(.hidden)
            .toolbarTopFade()
            .background(Color(.systemGroupedBackground))
            .navigationTitle(Text(verbatim: "Developer"))
            .navigationBarTitleDisplayMode(.inline)
        }

        /// Dev-only (Debug builds never ship). "Replay onboarding" resets the
        /// first-run flag; it closes Settings first so the sheet is out of the
        /// way before the overlay fades in.
        private var debugSection: some View {
            Section {
                LabeledContent {
                    Text(AppConfig.convexURL.host() ?? "unknown")
                } label: {
                    SettingsRowLabel(icon: "server.rack", title: "Backend")
                }
                .settingsRow()
                Button {
                    HomeInferenceService.shared.simulateFridayDeparture()
                } label: {
                    SettingsActionLabel(
                        icon: "figure.walk.departure", title: "Simulate Friday departure",
                        subtitle: "Run the leave-home path with a synthetic visit.",
                        accessory: "chevron.right"
                    )
                }
                .settingsRow()
                Button {
                    dismissSettings()
                    Task {
                        try? await Task.sleep(for: .milliseconds(400))
                        withAnimation(.smooth(duration: 0.5)) { onboarded = false }
                    }
                } label: {
                    SettingsActionLabel(
                        icon: "arrow.counterclockwise.circle.fill", title: "Replay onboarding",
                        subtitle: "Reset the first-run flow and show it again.",
                        accessory: "chevron.right"
                    )
                }
                .settingsRow()
                Button {
                    // TipKit only forgets before it starts, so the reset is a restart
                    UserDefaults.standard.set(true, forKey: AppTips.resetKey)
                    UserDefaults.standard.synchronize()
                    exit(0)
                } label: {
                    SettingsActionLabel(
                        icon: "lightbulb.fill", title: "Reset tips",
                        subtitle: "Closes Busu. Open it again and every tip can show.",
                        accessory: "chevron.right"
                    )
                }
                .settingsRow()
                Button {
                    if let url = URL(string: UIApplication.openSettingsURLString) {
                        UIApplication.shared.open(url)
                    }
                } label: {
                    SettingsActionLabel(
                        icon: "location.slash.fill", title: "Reset location permission",
                        subtitle: "Set Location to Never, then Ask Next Time, or reinstall the app.",
                        accessory: "arrow.up.right"
                    )
                }
                .settingsRow()
            } header: {
                Text("Debug")
            } footer: {
                Text(verbatim: "Simulator: xcrun simctl privacy booted reset location \(Bundle.main.bundleIdentifier ?? "")")
                    .font(.caption2.monospaced())
            }
        }

        /// Pins the real screens in a loading, empty, night, offline or app gate
        /// state (`StateOverride`), and opens the gallery of every state.
        private var developerSection: some View {
            @Bindable var overrides = DebugOverrides.shared
            return Section {
                NavigationLink {
                    WhatsNewDevView()
                } label: {
                    SettingsRowLabel(
                        icon: "sparkles", title: "What’s New",
                        subtitle: "Show the sheet, replay the update rules and tune its look live."
                    )
                }
                .settingsRow()
                NavigationLink {
                    PlusDevView()
                } label: {
                    SettingsRowLabel(
                        icon: "plus.circle.fill", title: "Busu+ paywall",
                        subtitle: "Open the paywall in any state, force access, move the gift’s end."
                    )
                }
                .settingsRow()
                NavigationLink {
                    MapPerformanceView()
                } label: {
                    SettingsRowLabel(
                        icon: "gauge.with.dots.needle.67percent", title: "Map performance",
                        subtitle: "Record line and station taps, switch parts off, export JSON."
                    )
                }
                .settingsRow()
                NavigationLink {
                    StateGalleryView()
                } label: {
                    SettingsRowLabel(
                        icon: "square.grid.2x2.fill", title: "State gallery",
                        subtitle: "Every loading, empty, night, offline and app gate state on one page."
                    )
                }
                .settingsRow()
                Button {
                    dismissSettings()
                    VinereaVerdeAnnouncement.shared.requestPreview()
                } label: {
                    SettingsActionLabel(
                        icon: "leaf.fill", title: "Show Vinerea Verde pill",
                        subtitle: "On the map now, whatever the day, even if it showed today.",
                        accessory: "chevron.right"
                    )
                }
                .settingsRow()
                Picker(selection: $overrides.value.brandTone) {
                    Text(verbatim: "Off (real day)").tag(BrandTone?.none)
                    Text(verbatim: "Green").tag(BrandTone?.some(.green))
                    Text(verbatim: "Purple").tag(BrandTone?.some(.purple))
                } label: {
                    SettingsRowLabel(
                        icon: "paintpalette.fill", title: "Force Vinerea Verde green",
                        subtitle: "The whole app turns green, or stays purple, whatever the day."
                    )
                }
                .pickerStyle(.menu)
                .settingsRow()
                Picker(selection: $overrides.value.liveStatus) {
                    Text(verbatim: "Off (real)").tag(LiveStatus?.none)
                    Text(verbatim: "Loading").tag(LiveStatus?.some(.loading))
                    Text(verbatim: "Offline").tag(LiveStatus?.some(.offline))
                    Text(verbatim: "Night").tag(LiveStatus?.some(.asleep))
                } label: {
                    SettingsRowLabel(
                        icon: "dot.radiowaves.left.and.right", title: "Force live status",
                        subtitle: "The map pill, its buses and the station sheets follow it."
                    )
                }
                .pickerStyle(.menu)
                .settingsRow()
                Picker(selection: $overrides.value.appGate) {
                    Text(verbatim: "Off (real)").tag(AppGateOverride?.none)
                    Text(verbatim: "Update required").tag(AppGateOverride?.some(.updateRequired))
                    Text(verbatim: "Maintenance").tag(AppGateOverride?.some(.maintenance))
                } label: {
                    SettingsRowLabel(
                        icon: "lock.fill", title: "Force app gate",
                        subtitle: "Covers the whole app right away. Quit the app to lift it."
                    )
                }
                .pickerStyle(.menu)
                .settingsRow()
                VStack(alignment: .leading, spacing: DS.Space.s) {
                    SettingsRowLabel(
                        icon: "link", title: "Status URL",
                        subtitle: "Where the app gate reads status.json. Empty reads the live one."
                    )
                    TextField(text: $overrides.value.statusURL, prompt: Text(verbatim: AppGate.statusURL.absoluteString)) {
                        Text(verbatim: "Status URL")
                    }
                    .font(.footnote.monospaced())
                    .keyboardType(.URL)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .submitLabel(.done)
                    .onSubmit { Task { await AppGate.shared.check() } }
                }
                .settingsRow()
                SettingsToggle(
                    isOn: $overrides.value.holdLoading, icon: "hourglass", title: "Hold loading",
                    subtitle: "Skeletons and the loading pill stay up after data arrives."
                )
                SettingsToggle(
                    isOn: $overrides.value.forceEmpty, icon: "tray.fill", title: "Force empty",
                    subtitle: "No arrivals at stations, favourites hidden, no line has a timetable."
                )
                Picker(selection: $overrides.value.illustrations) {
                    Text(verbatim: "Signage (B)").tag(IllustrationSet.signage)
                    Text(verbatim: "Soft (A)").tag(IllustrationSet.soft)
                    Text(verbatim: "SF Symbols").tag(IllustrationSet.symbols)
                } label: {
                    SettingsRowLabel(
                        icon: "photo.fill", title: "Illustrations",
                        subtitle: "The art the empty states draw."
                    )
                }
                .pickerStyle(.menu)
                .settingsRow()
                SettingsToggle(
                    isOn: $overrides.showsMapScale, icon: "ruler.fill", title: "Map zoom readout",
                    subtitle: "Metres per point, metres across and whether buses cluster, under the settings button."
                )
                SettingsToggle(
                    isOn: $overrides.hidesScheduleStations, icon: "tram.fill", title: "Hide stations on Schedules",
                    subtitle: "Leaves starred stations off the board, to compare scrolling."
                )
                soloCutoffRow
                Button {
                    overrides.reset()
                    MapPerformance.shared.reset()
                } label: {
                    SettingsActionLabel(icon: "arrow.uturn.backward.circle.fill", title: "Reset all", accessory: "xmark")
                }
                .disabled(overrides.value == StateOverride() && MapPerformance.shared.isDefault)
                .settingsRow()
            } header: {
                Text(verbatim: "Developer")
            }
        }
    }

    private extension DeveloperSettingsView {
        /// Tunes the cluster engine's solo cut-off; the map re-clusters as it moves.
        var soloCutoffRow: some View {
            @Bindable var overrides = DebugOverrides.shared
            let shipping = DebugOverrides.shippingSoloCutoff
            return VStack(alignment: .leading, spacing: DS.Space.s) {
                HStack {
                    SettingsRowLabel(
                        icon: "circle.grid.3x3.fill", title: "Solo cut-off",
                        subtitle: "Zoomed in past this, every bus is its own marker."
                    )
                    Spacer()
                    Text(verbatim: "\(overrides.soloCutoff.formatted(.number.precision(.fractionLength(1)))) m/pt")
                        .font(.body.monospacedDigit())
                        .contentTransition(.numericText(value: overrides.soloCutoff))
                        .animation(.snappy, value: overrides.soloCutoff)
                }
                HStack(spacing: DS.Space.m) {
                    Slider(
                        value: Binding(
                            get: { overrides.soloCutoff },
                            set: { overrides.soloCutoff = ($0 * 10).rounded() / 10 }
                        ),
                        in: 0.4 ... 3.0,
                        step: 0.1
                    )
                    .accessibilityLabel(Text(verbatim: "Solo cut-off"))
                    Button {
                        overrides.soloCutoff = shipping
                    } label: {
                        Image(systemName: "arrow.uturn.backward.circle.fill")
                            .font(.title3)
                    }
                    .buttonStyle(.borderless)
                    .disabled(overrides.soloCutoff == shipping)
                    .accessibilityLabel(Text(verbatim: "Reset to \(shipping) m/pt"))
                }
                .tint(Color.brandAccent)
            }
            .settingsRow()
        }
    }

#endif
