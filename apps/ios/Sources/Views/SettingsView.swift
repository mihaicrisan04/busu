import SwiftUI

/// Settings sheet, Flighty-style: an inline title over rows that dissolve under
/// the bar (like Search and Schedules),
/// monochrome glyph rows split by hairlines under small caps headers, and one
/// sub-page per feature that needs explaining. "Detailed bus markers" is
/// backed by `AppSettings`; appearance is device-local. No accounts by design —
/// the app is anonymous, keyed by device (see
/// BUSU-10).
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @EnvironmentObject private var settings: AppSettings
    @AppStorage("appearance") private var appearance: AppAppearance = .system
    @AppStorage("onboarded") private var onboarded = false
    @AppStorage("pref.showBuyTickets") private var showBuyTickets = true
    @AppStorage(StationArrivalsSheet.opensOnLockScreenKey) private var opensStationsOnLockScreen = true
    @AppStorage(StationArrivalsSheet.showsLinesOnMapKey) private var showsStationLinesOnMap = false
    @State private var closeFeedback = false
    @State private var showSupportEmail = false
    @AppStorage(Telemetry.enabledKey) private var shareUsageData = true
    @State private var whatsNew: WhatsNewContent?

    var body: some View {
        NavigationStack {
            List {
                if PlusPaywallPresenter.isAvailable {
                    plusSection
                }
                mapSection
                linePageSection
                stationPageSection
                widgetsSection
                appearanceSection
                notificationsSection
                privacySection
                supportSection
                aboutSection
                #if DEBUG
                    debugSection
                    developerSection
                #endif
                signature
            }
            .listStyle(.grouped)
            .scrollContentBackground(.hidden)
            .toolbarTopFade()
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    CloseButton {
                        closeFeedback.toggle()
                        dismiss()
                    }
                }
            }
            .sensoryFeedback(.impact, trigger: closeFeedback)
            .sheet(item: $whatsNew) { WhatsNewSheet(content: $0) }
            .onChange(of: settings.detailedPins) { _, on in
                Telemetry.track(.settingChanged(name: "detailed_bus_markers", value: String(on)))
            }
            .onChange(of: showBuyTickets) { _, on in
                Telemetry.track(.settingChanged(name: "show_buy_tickets", value: String(on)))
            }
            .onChange(of: opensStationsOnLockScreen) { _, on in
                Telemetry.track(.settingChanged(name: "station_on_lock_screen", value: String(on)))
            }
            .onChange(of: showsStationLinesOnMap) { _, on in
                Telemetry.track(.settingChanged(name: "station_lines_on_map", value: String(on)))
            }
            .onChange(of: appearance) { _, theme in
                Telemetry.track(.settingChanged(name: "theme", value: theme.rawValue))
            }
            // sent while tracking is on: after opting in, before opting out
            .onChange(of: shareUsageData) { _, on in
                let event = AnalyticsEvent.settingChanged(name: "share_usage_data", value: String(on))
                if on {
                    Telemetry.apply(enabled: true)
                }
                Telemetry.track(event)
                if !on {
                    Telemetry.apply(enabled: false)
                }
            }
        }
    }

    // MARK: - Sections

    /// Busu+ on its own at the top, Flighty Pro's way: a purple row between
    /// two purple hairlines.
    private var plusSection: some View {
        Section {
            Button {
                PlusPaywallPresenter.present(.settings)
            } label: {
                PlusSettingsRow(status: plusStatus)
            }
            .listRowBackground(Color.clear)
        }
        .listSectionSeparator(.visible)
        .listSectionSeparatorTint(PlusPalette.accent.opacity(0.4))
    }

    private var plusStatus: LocalizedStringKey {
        switch PlusStore.shared.access {
        case let .gift(until): "Free until \(day(until))"
        case .free: PlusOffer.cheapestMonth.map { "From \($0) a month" } ?? "Widgets, the Lock Screen and icons"
        case .lifetime, .subscribed(plan: .lifetime, _, _, _): "Lifetime"
        case .subscribed(_, _, _, inGrace: true): "Payment didn’t go through"
        case let .subscribed(.yearly, until?, true, _): "Yearly · renews \(day(until))"
        case let .subscribed(.yearly, until?, false, _): "Yearly · ends \(day(until))"
        case let .subscribed(.monthly, until?, true, _): "Monthly · renews \(day(until))"
        case let .subscribed(.monthly, until?, false, _): "Monthly · ends \(day(until))"
        case .subscribed(plan: .yearly, _, _, _): "Yearly plan"
        case .subscribed(plan: .monthly, _, _, _): "Monthly plan"
        }
    }

    /// "8 martie", "March 8"
    private func day(_ date: Date) -> Text {
        Text(date, format: .dateTime.day().month(.wide))
    }

    private var mapSection: some View {
        Section {
            Toggle(isOn: $settings.detailedPins) {
                rowLabel(
                    "bus.fill", "Detailed bus markers",
                    "Show the vehicle type and line number on each bus, not just the number."
                )
            }
            .tint(Color.brandAccent)
            .settingsRow()
        } header: {
            Text("Map")
        }
    }

    private var linePageSection: some View {
        Section {
            Toggle(isOn: $showBuyTickets) {
                rowLabel(
                    "ticket.fill", "Buy a ticket",
                    "Show SMS and 24pay ticket shortcuts at the top of each line."
                )
            }
            .tint(Color.brandAccent)
            .settingsRow()
        } header: {
            Text("Line page")
        }
    }

    /// Off without Busu+ after the gift, and switching it on opens the paywall.
    private var opensOnLockScreen: Binding<Bool> {
        let live = LiveActivityController.shared
        return Binding {
            opensStationsOnLockScreen && !live.isLocked
        } set: { on in
            if on, live.isLocked {
                PlusPaywallPresenter.present(.liveActivity, slide: .lockScreen)
            } else {
                opensStationsOnLockScreen = on
            }
        }
    }

    private var stationPageSection: some View {
        Section {
            Toggle(isOn: opensOnLockScreen) {
                SettingsRowLabel(
                    icon: "platter.filled.bottom.iphone", title: "Lock Screen",
                    subtitle: "Opening a station puts its next buses on the Lock Screen for 30 minutes.",
                    needsPlus: LiveActivityController.shared.isLocked
                )
            }
            .tint(Color.brandAccent)
            .settingsRow()
            Toggle(isOn: $showsStationLinesOnMap) {
                rowLabel(
                    "point.topleft.down.to.point.bottomright.curvepath", "Lines on the map",
                    "Shows faintly where the station's lines go."
                )
            }
            .tint(Color.brandAccent)
            .settingsRow()
        } header: {
            Text("Station page")
        }
    }

    private var appearanceSection: some View {
        Section {
            Picker(selection: $appearance) {
                ForEach(AppAppearance.allCases) { Text($0.label).tag($0) }
            } label: {
                rowLabel("circle.lefthalf.filled", "Theme")
            }
            .pickerStyle(.menu)
            .settingsRow()
            NavigationLink {
                AppIconSettingsView()
            } label: {
                LabeledContent {
                    Text(AppIconStore.shared.current.name)
                } label: {
                    rowLabel("app.fill", "App icon")
                }
            }
            .settingsRow()
            Button {
                open(UIApplication.openSettingsURLString)
            } label: {
                rowAction(rowLabel("globe", "Language"), value: appLanguage)
            }
            .accessibilityHint("Opens Settings")
            .settingsRow()
        } header: {
            Text("Appearance")
        }
    }

    private var widgetsSection: some View {
        Section {
            NavigationLink {
                WidgetSettingsView()
            } label: {
                rowLabel("square.grid.2x2.fill", "Timetable widgets")
            }
            .settingsRow()
        } header: {
            Text("Widgets")
        }
    }

    private var notificationsSection: some View {
        Section {
            NavigationLink {
                NotificationSettingsView()
            } label: {
                rowLabel("leaf.fill", "Vinerea Verde")
            }
            .settingsRow()
        } header: {
            Text("Notifications")
        }
    }

    private var privacySection: some View {
        Section {
            Toggle(isOn: $shareUsageData) {
                rowLabel(
                    "chart.bar.fill", "Share anonymous usage data",
                    "Crash reports and anonymous usage help me fix and improve Busu. Never your location or who you are."
                )
            }
            .tint(Color.brandAccent)
            .settingsRow()
        } header: {
            Text("Privacy")
        }
    }

    private var supportSection: some View {
        Section {
            linkRow("questionmark.circle.fill", "Help", url: AppLinks.help)
            Button {
                Telemetry.track(.feedbackTapped)
                sendFeedback()
            } label: {
                rowAction(rowLabel("envelope.fill", "Send feedback"))
            }
            .accessibilityHint("Opens Mail")
            .settingsRow()
            // no mail app to take the mailto: link
            .alert("Send feedback", isPresented: $showSupportEmail) {
                Button("Copy email address") {
                    UIPasteboard.general.string = AppLinks.supportEmail
                }
                Button("Done", role: .cancel) {}
            } message: {
                Text(verbatim: AppLinks.supportEmail)
            }
        } header: {
            Text("Support")
        }
    }

    private var aboutSection: some View {
        Section {
            LabeledContent {
                Text(appVersion)
            } label: {
                rowLabel("info.circle.fill", "Version")
            }
            .settingsRow()
            if let latest = WhatsNewStore.shared.latest {
                Button {
                    whatsNew = WhatsNewStore.shared.pending ?? latest
                    WhatsNewStore.shared.markSeen()
                } label: {
                    rowAction(rowLabel("sparkles", "What’s new"), accessory: "chevron.right")
                }
                .settingsRow()
            }
            linkRow("hand.raised.fill", "Privacy Policy", url: AppLinks.privacy)
            linkRow("doc.text.fill", "Terms of Service", url: AppLinks.terms)
        } header: {
            Text("About")
        } footer: {
            VStack(alignment: .leading, spacing: DS.Space.xs) {
                Text("Live data from Tranzy · CTP Cluj-Napoca")
                // exact wording required by the CTP Cluj open-data terms (docs/compliance/tranzy)
                Text(verbatim: "Copyright © Romania, 2023, Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA. All rights reserved.")
            }
        }
    }

    #if DEBUG

        /// Dev-only (Debug builds never ship). "Replay onboarding" resets the
        /// first-run flag; it dismisses first so the sheet is out of the way
        /// before the overlay fades in.
        private var debugSection: some View {
            Section {
                LabeledContent {
                    Text(AppConfig.convexURL.host() ?? "unknown")
                } label: {
                    rowLabel("server.rack", "Backend")
                }
                .settingsRow()
                Button {
                    HomeInferenceService.shared.simulateFridayDeparture()
                } label: {
                    rowAction(
                        rowLabel(
                            "figure.walk.departure", "Simulate Friday departure",
                            "Run the leave-home path with a synthetic visit."
                        ),
                        accessory: "chevron.right"
                    )
                }
                .settingsRow()
                Button {
                    dismiss()
                    Task {
                        try? await Task.sleep(for: .milliseconds(400))
                        withAnimation(.smooth(duration: 0.5)) { onboarded = false }
                    }
                } label: {
                    rowAction(
                        rowLabel(
                            "arrow.counterclockwise.circle.fill", "Replay onboarding",
                            "Reset the first-run flow and show it again."
                        ),
                        accessory: "chevron.right"
                    )
                }
                .settingsRow()
                Button {
                    if let url = URL(string: UIApplication.openSettingsURLString) {
                        UIApplication.shared.open(url)
                    }
                } label: {
                    rowAction(
                        rowLabel(
                            "location.slash.fill", "Reset location permission",
                            "Set Location to Never, then Ask Next Time, or reinstall the app."
                        ),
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
                    rowLabel(
                        "sparkles", "What’s New",
                        "Show the sheet, replay the update rules and tune its look live."
                    )
                }
                .settingsRow()
                NavigationLink {
                    PlusDevView()
                } label: {
                    rowLabel(
                        "plus.circle.fill", "Busu+ paywall",
                        "Open the paywall in any state, force access, move the gift's end."
                    )
                }
                .settingsRow()
                NavigationLink {
                    StateGalleryView()
                } label: {
                    rowLabel(
                        "square.grid.2x2.fill", "State gallery",
                        "Every loading, empty, night, offline and app gate state on one page."
                    )
                }
                .settingsRow()
                Button {
                    dismiss()
                    VinereaVerdeAnnouncement.shared.requestPreview()
                } label: {
                    rowAction(
                        rowLabel(
                            "leaf.fill", "Show Vinerea Verde pill",
                            "On the map now, whatever the day, even if it showed today."
                        ),
                        accessory: "chevron.right"
                    )
                }
                .settingsRow()
                Picker(selection: $overrides.value.brandTone) {
                    Text(verbatim: "Off (real day)").tag(BrandTone?.none)
                    Text(verbatim: "Green").tag(BrandTone?.some(.green))
                    Text(verbatim: "Purple").tag(BrandTone?.some(.purple))
                } label: {
                    rowLabel(
                        "paintpalette.fill", "Force Vinerea Verde green",
                        "The whole app turns green, or stays purple, whatever the day."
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
                    rowLabel(
                        "dot.radiowaves.left.and.right", "Force live status",
                        "The map pill, its buses and the station sheets follow it."
                    )
                }
                .pickerStyle(.menu)
                .settingsRow()
                Picker(selection: $overrides.value.appGate) {
                    Text(verbatim: "Off (real)").tag(AppGateOverride?.none)
                    Text(verbatim: "Update required").tag(AppGateOverride?.some(.updateRequired))
                    Text(verbatim: "Maintenance").tag(AppGateOverride?.some(.maintenance))
                } label: {
                    rowLabel(
                        "lock.fill", "Force app gate",
                        "Covers the whole app right away. Quit the app to lift it."
                    )
                }
                .pickerStyle(.menu)
                .settingsRow()
                VStack(alignment: .leading, spacing: DS.Space.s) {
                    rowLabel("link", "Status URL", "Where the app gate reads status.json. Empty reads the live one.")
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
                Toggle(isOn: $overrides.value.holdLoading) {
                    rowLabel(
                        "hourglass", "Hold loading",
                        "Skeletons and the loading pill stay up after data arrives."
                    )
                }
                .tint(Color.brandAccent)
                .settingsRow()
                Toggle(isOn: $overrides.value.forceEmpty) {
                    rowLabel(
                        "tray.fill", "Force empty",
                        "No arrivals at stations, favourites hidden, no line has a timetable."
                    )
                }
                .tint(Color.brandAccent)
                .settingsRow()
                Picker(selection: $overrides.value.illustrations) {
                    Text(verbatim: "Signage (B)").tag(IllustrationSet.signage)
                    Text(verbatim: "Soft (A)").tag(IllustrationSet.soft)
                    Text(verbatim: "SF Symbols").tag(IllustrationSet.symbols)
                } label: {
                    rowLabel("photo.fill", "Illustrations", "The art the empty states draw.")
                }
                .pickerStyle(.menu)
                .settingsRow()
                Toggle(isOn: $overrides.showsMapScale) {
                    rowLabel(
                        "ruler.fill", "Map zoom readout",
                        "Metres per point, metres across and whether buses cluster, under the settings button."
                    )
                }
                .tint(Color.brandAccent)
                .settingsRow()
                Toggle(isOn: $overrides.hidesScheduleStations) {
                    rowLabel("tram.fill", "Hide stations on Schedules", "Leaves starred stations off the board, to compare scrolling.")
                }
                .tint(Color.brandAccent)
                .settingsRow()
                soloCutoffRow
                Button {
                    overrides.reset()
                } label: {
                    rowAction(rowLabel("arrow.uturn.backward.circle.fill", "Reset all"), accessory: "xmark")
                }
                .disabled(overrides.value == StateOverride())
                .settingsRow()
            } header: {
                Text(verbatim: "Developer")
            }
        }

        /// Tunes the cluster engine's solo cut-off; the map re-clusters as it moves.
        private var soloCutoffRow: some View {
            @Bindable var overrides = DebugOverrides.shared
            let shipping = DebugOverrides.shippingSoloCutoff
            return VStack(alignment: .leading, spacing: DS.Space.s) {
                HStack {
                    rowLabel("circle.grid.3x3.fill", "Solo cut-off", "Zoomed in past this, every bus is its own marker.")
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
    #endif

    /// One quiet line and a small app icon to sign off the page — Flighty ends
    /// its settings the same way.
    private var signature: some View {
        Section {
            VStack(spacing: DS.Space.m) {
                Text("See you at the stop.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                BusuIcon(size: 32, cornerRadius: 7)
                    .accessibilityHidden(true)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, DS.Space.l)
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
        }
        .listSectionSeparator(.hidden)
    }

    // MARK: - Row building blocks

    private func rowLabel(
        _ icon: String, _ title: LocalizedStringKey, _ subtitle: LocalizedStringKey? = nil
    ) -> some View {
        SettingsRowLabel(icon: icon, title: title, subtitle: subtitle)
    }

    /// Wrap a `rowLabel` as a tappable action row: pushes a trailing accessory
    /// to the edge and makes the whole row hit-test. The accessory is
    /// decorative — hidden from VoiceOver, which reads the title (+ the
    /// Button's hint). Defaults to the "leaves the app" arrow.
    private func rowAction(
        _ label: some View, value: String? = nil, accessory: String = "arrow.up.right"
    ) -> some View {
        HStack(spacing: DS.Space.s) {
            label
            Spacer(minLength: DS.Space.s)
            if let value {
                Text(verbatim: value)
                    .foregroundStyle(.secondary)
            }
            Image(systemName: accessory)
                .font(.footnote.weight(.semibold))
                .foregroundStyle(.tertiary)
                .accessibilityHidden(true)
        }
        .contentShape(.rect)
    }

    private func linkRow(_ icon: String, _ title: LocalizedStringKey, url: String) -> some View {
        Button {
            open(url)
        } label: {
            rowAction(rowLabel(icon, title))
        }
        .accessibilityHint("Opens in browser")
        .settingsRow()
    }

    // MARK: - Helpers

    private func open(_ string: String) {
        guard let url = URL(string: string) else { return }
        openURL(url)
    }

    private func sendFeedback() {
        guard let url = URL(string: AppLinks.feedback(version: appVersion)) else { return }
        openURL(url) { accepted in
            if !accepted {
                showSupportEmail = true
            }
        }
    }

    /// The language the app runs in, named in itself ("Română", "English").
    private var appLanguage: String {
        let code = Bundle.main.preferredLocalizations.first ?? "en"
        let locale = Locale(identifier: code)
        return locale.localizedString(forLanguageCode: code)?.capitalized(with: locale) ?? code
    }

    private var appVersion: String {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "—"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String
        return build.map { "\(version) (\($0))" } ?? version
    }
}

/// The sheet's close X — the native glass circle on iOS 26, a plain `xmark`
/// before it. Monochrome either way, like every other floating control.
private struct CloseButton: View {
    let action: () -> Void

    var body: some View {
        Group {
            if #available(iOS 26, *) {
                Button(role: .close, action: action)
            } else {
                Button(action: action) {
                    Image(systemName: "xmark")
                }
                .accessibilityLabel("Close")
            }
        }
        .tint(.primary)
    }
}

/// Outbound links, in one place. All pages are live on busu-cluj.app, in the
/// language the app runs in (Romanian at the root, English under /en).
enum AppLinks {
    private static let site = Bundle.main.preferredLocalizations.first == "ro"
        ? "https://busu-cluj.app"
        : "https://busu-cluj.app/en"
    static let help = "\(site)/help"
    static let privacy = "\(site)/privacy"
    static let terms = "\(site)/terms"
    static let changelog = URL(string: "\(site)/changelog")!
    static let supportEmail = "mihai@busu-cluj.app"

    /// `mailto:` prefilled with a subject and the app version, so feedback
    /// arrives with the build already attached.
    static func feedback(version: String) -> String {
        let subject = "Busu Cluj feedback"
        let body = "\n\nApp version: \(version)"
        let query = [("subject", subject), ("body", body)]
            .compactMap { key, value in
                value.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed)
                    .map { "\(key)=\($0)" }
            }
            .joined(separator: "&")
        return "mailto:\(supportEmail)?\(query)"
    }
}
