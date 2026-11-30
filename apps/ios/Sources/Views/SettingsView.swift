import SwiftUI

/// Settings sheet, Flighty-style: an inline title over rows that dissolve under
/// the bar (like Search and Schedules), monochrome glyph rows split by
/// hairlines under small caps headers, and one sub-page per feature that needs
/// explaining. Sections: Busu+, Map & lines, Outside the app, Appearance,
/// Privacy, Help & feedback, About, and Developer in Debug builds. "Detailed
/// bus markers" is backed by `AppSettings`; the rest is device-local. No
/// accounts by design: the app is anonymous, keyed by device (BUSU-10).
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase
    @EnvironmentObject private var settings: AppSettings
    @AppStorage("appearance") private var appearance: AppAppearance = .system
    @AppStorage("pref.showBuyTickets") private var showBuyTickets = true
    @AppStorage(StationArrivalsSheet.opensOnLockScreenKey) private var opensStationsOnLockScreen = true
    @AppStorage(StationArrivalsSheet.showsLinesOnMapKey) private var showsStationLinesOnMap = false
    @AppStorage(NotificationService.enabledKey) private var fridayReminder = false
    @AppStorage(Telemetry.enabledKey) private var shareUsageData = true
    @State private var closeFeedback = false
    @State private var showSupportEmail = false
    @State private var whatsNew: WhatsNewContent?
    @State private var showsGift = false
    /// Not observable: re-read on appear and whenever the app comes back.
    @State private var remindsOnLeavingHome = HomeInferenceService.shared.hasAlwaysAuthorization

    var body: some View {
        NavigationStack {
            tracksChanges(list)
                .sheet(item: $whatsNew) { WhatsNewSheet(content: $0) }
                // on the list: a destination declared inside its lazy rows is ignored
                .navigationDestination(isPresented: $showsGift) { PlusGiftView() }
                .onAppear {
                    remindsOnLeavingHome = HomeInferenceService.shared.hasAlwaysAuthorization
                }
                .onChange(of: scenePhase) { _, phase in
                    if phase == .active {
                        remindsOnLeavingHome = HomeInferenceService.shared.hasAlwaysAuthorization
                    }
                }
        }
    }

    private var list: some View {
        List {
            if PlusPaywallPresenter.isAvailable {
                plusSection
            }
            mapAndLinesSection
            outsideTheAppSection
            appearanceSection
            privacySection
            helpSection
            aboutSection
            #if DEBUG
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
    }

    /// One `setting_changed` per change, named as in PostHog.
    private func tracksChanges(_ content: some View) -> some View {
        content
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
            .onChange(of: BrandTheme.shared.greenOnFridays) { _, on in
                Telemetry.track(.settingChanged(name: "green_on_fridays", value: String(on)))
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

    // MARK: - Sections

    /// Busu+ on its own at the top, Flighty Pro's way: a purple row between
    /// two purple hairlines. During the gift it opens what the gift is; in
    /// every other state, the paywall.
    private var plusSection: some View {
        Section {
            Button {
                if isGift {
                    showsGift = true
                } else {
                    PlusPaywallPresenter.present(.settings)
                }
            } label: {
                PlusSettingsRow(status: plusStatus, symbol: isGift ? "gift.fill" : nil)
            }
            .listRowBackground(Color.clear)
        }
        .listSectionSeparator(.visible)
        .listSectionSeparatorTint(PlusPalette.accent.opacity(0.4))
    }

    private var isGift: Bool {
        PlusStore.shared.access.giftEndsAt != nil
    }

    private var plusStatus: LocalizedStringKey {
        switch PlusStore.shared.access {
        case let .gift(until): "Already on, free until \(Plus.day(until))"
        case .free: PlusOffer.cheapestMonth.map { "From \($0) a month" } ?? "Widgets, the Lock Screen and icons"
        case .lifetime, .subscribed(plan: .lifetime, _, _, _): "Lifetime"
        case .subscribed(_, _, _, inGrace: true): "Payment didn’t go through"
        case let .subscribed(.yearly, until?, true, _): "Yearly · renews \(Plus.day(until))"
        case let .subscribed(.yearly, until?, false, _): "Yearly · ends \(Plus.day(until))"
        case let .subscribed(.monthly, until?, true, _): "Monthly · renews \(Plus.day(until))"
        case let .subscribed(.monthly, until?, false, _): "Monthly · ends \(Plus.day(until))"
        case .subscribed(plan: .yearly, _, _, _): "Yearly plan"
        case .subscribed(plan: .monthly, _, _, _): "Monthly plan"
        }
    }

    private var mapAndLinesSection: some View {
        Section {
            SettingsToggle(
                isOn: $settings.detailedPins, icon: "bus.fill", title: "Detailed bus markers",
                subtitle: "Show the vehicle type and line number on each bus, not just the number."
            )
            SettingsToggle(
                isOn: $showsStationLinesOnMap, icon: "point.topleft.down.to.point.bottomright.curvepath",
                title: "Lines on the map",
                subtitle: "When you open a station, its lines show faintly on the map."
            )
            SettingsToggle(
                isOn: $showBuyTickets, icon: "ticket.fill", title: "Buy a ticket",
                subtitle: "Show SMS and 24pay ticket shortcuts at the top of each line."
            )
        } header: {
            Text("Map & lines")
        }
    }

    /// Off without Busu+ after the gift, and switching it on opens the paywall
    /// on the Live Activities page.
    private var opensOnLockScreen: Binding<Bool> {
        let live = LiveActivityController.shared
        return Binding {
            opensStationsOnLockScreen && !live.isLocked
        } set: { on in
            if on, live.isLocked {
                PlusPaywallPresenter.present(.liveActivity, slide: .stationWatch)
            } else {
                opensStationsOnLockScreen = on
            }
        }
    }

    private var outsideTheAppSection: some View {
        Section {
            NavigationLink {
                WidgetSettingsView()
            } label: {
                SettingsRowLabel(icon: "square.grid.2x2.fill", title: "Timetable widgets")
            }
            .settingsRow()
            SettingsToggle(
                isOn: opensOnLockScreen, icon: "platter.filled.bottom.iphone", title: "Lock Screen",
                subtitle: "Opening a station puts its next buses on the Lock Screen for 30 minutes."
            )
            NavigationLink {
                NotificationSettingsView()
            } label: {
                LabeledContent {
                    Text(fridayReminderValue)
                } label: {
                    SettingsRowLabel(icon: "leaf.fill", title: "Friday reminder")
                }
            }
            .settingsRow()
        } header: {
            Text("Outside the app")
        }
    }

    private var fridayReminderValue: LocalizedStringKey {
        if !fridayReminder {
            return "Off"
        }
        return remindsOnLeavingHome ? "When you leave home" : "At 7:30"
    }

    private var appearanceSection: some View {
        @Bindable var theme = BrandTheme.shared
        return Section {
            Picker(selection: $appearance) {
                ForEach(AppAppearance.allCases) { Text($0.label).tag($0) }
            } label: {
                SettingsRowLabel(icon: "circle.lefthalf.filled", title: "Theme")
            }
            .pickerStyle(.menu)
            .tint(Color.brandAccent)
            .settingsRow()
            NavigationLink {
                AppIconSettingsView()
            } label: {
                LabeledContent {
                    Text(AppIconStore.shared.current.name)
                } label: {
                    SettingsRowLabel(icon: "app.fill", title: "App icon")
                }
            }
            .settingsRow()
            SettingsToggle(
                isOn: $theme.greenOnFridays, icon: "paintpalette.fill", title: "Green on Fridays",
                subtitle: "Busu turns green all Friday"
            )
            Button {
                open(UIApplication.openSettingsURLString)
            } label: {
                SettingsActionLabel(icon: "globe", title: "Language", value: appLanguage)
            }
            .accessibilityHint("Opens Settings")
            .settingsRow()
        } header: {
            Text("Appearance")
        }
    }

    private var privacySection: some View {
        Section {
            SettingsToggle(
                isOn: $shareUsageData, icon: "chart.bar.fill", title: "Share anonymous usage data",
                subtitle: "Crash reports and anonymous usage help me fix and improve Busu. Never your location or who you are."
            )
            linkRow("hand.raised.fill", "Privacy Policy", url: AppLinks.privacy)
        } header: {
            Text("Privacy")
        }
    }

    private var helpSection: some View {
        Section {
            linkRow("questionmark.circle.fill", "Help", url: AppLinks.help)
            Button {
                Telemetry.track(.feedbackTapped)
                sendFeedback()
            } label: {
                SettingsActionLabel(icon: "envelope.fill", title: "Send feedback")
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
            Text("Help & feedback")
        }
    }

    private var aboutSection: some View {
        Section {
            LabeledContent {
                Text(appVersion)
            } label: {
                SettingsRowLabel(icon: "info.circle.fill", title: "Version")
            }
            .settingsRow()
            if let latest = WhatsNewStore.shared.latest {
                Button {
                    whatsNew = WhatsNewStore.shared.pending ?? latest
                    WhatsNewStore.shared.markSeen()
                } label: {
                    SettingsActionLabel(icon: "sparkles", title: "What’s new", accessory: "chevron.right")
                }
                .settingsRow()
            }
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
        /// Debug builds only: every developer tool, one push away.
        private var developerSection: some View {
            Section {
                NavigationLink {
                    DeveloperSettingsView { dismiss() }
                } label: {
                    SettingsRowLabel(icon: "chevron.left.forwardslash.chevron.right", title: "Developer")
                }
                .settingsRow()
            }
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
}

// MARK: - Row building blocks

extension SettingsView {
    private func linkRow(_ icon: String, _ title: LocalizedStringKey, url: String) -> some View {
        Button {
            open(url)
        } label: {
            SettingsActionLabel(icon: icon, title: title)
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
