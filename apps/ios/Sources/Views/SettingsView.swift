import SwiftUI

/// Settings sheet — minimal, grouped, native; the home for user preferences as
/// they grow. "Detailed bus markers" is backed by Convex (`AppSettings`);
/// appearance is device-local. No accounts by design — the app is anonymous, keyed by device
/// (see .claude/plans/backlog/clerk-auth-deferred.md). Add a row by dropping it
/// into the matching section.
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @EnvironmentObject private var settings: AppSettings
    @AppStorage("appearance") private var appearance: AppAppearance = .system
    @AppStorage("onboarded") private var onboarded = false
    @AppStorage("floatingButtonLabels") private var floatingButtonLabels = true
    @AppStorage(NotificationService.enabledKey) private var fridayReminder = false
    @State private var showLeaveHomeUpgrade = false
    @State private var doneFeedback = false

    var body: some View {
        NavigationStack {
            List {
                mapSection
                appearanceSection
                notificationsSection
                supportSection
                aboutSection
                #if DEBUG
                    debugSection
                #endif
                footer
            }
            .listStyle(.insetGrouped)
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        doneFeedback.toggle()
                        dismiss()
                    }
                    .fontWeight(.semibold)
                }
            }
            .sensoryFeedback(.impact, trigger: doneFeedback)
            // sheet/onChange must attach to the List — on a Section the nested
            // presentation collapses when the list re-renders
            .onChange(of: fridayReminder) { _, enabled in
                Task {
                    if enabled {
                        if await NotificationService.requestAuthorization() {
                            await NotificationService.scheduleFridayFallback()
                            if HomeInferenceService.shared.hasAlwaysAuthorization {
                                HomeInferenceService.shared.start()
                            } else {
                                showLeaveHomeUpgrade = true
                            }
                        } else {
                            fridayReminder = false
                        }
                    } else {
                        NotificationService.cancelFridayFallback()
                        HomeInferenceService.shared.stop()
                    }
                }
            }
            .sheet(isPresented: $showLeaveHomeUpgrade) {
                LeaveHomeUpgradeSheet {
                    HomeInferenceService.shared.requestAlwaysAuthorization()
                    HomeInferenceService.shared.start()
                }
                .presentationDetents([.medium])
            }
        }
    }

    // MARK: - Map

    private var mapSection: some View {
        Section {
            Toggle(isOn: $settings.detailedPins) {
                rowLabel(
                    "bus.fill", .purple, "Detailed bus markers",
                    "Show the vehicle type and line number on each bus, not just the number."
                )
            }
        } header: {
            Text("Map")
        }
    }

    // MARK: - Appearance

    private var appearanceSection: some View {
        Section {
            Picker(selection: $appearance) {
                ForEach(AppAppearance.allCases) { Text($0.label).tag($0) }
            } label: {
                rowLabel("circle.lefthalf.filled", .indigo, "Appearance")
            }
            .pickerStyle(.menu)
            Toggle(isOn: $floatingButtonLabels) {
                rowLabel(
                    "capsule.fill", .teal, "Floating button labels",
                    "Show text next to the quick buttons on a line's page."
                )
            }
        } footer: {
            Text("Theme is saved on this device.")
        }
    }

    // MARK: - Notifications

    private var notificationsSection: some View {
        Section {
            Toggle(isOn: $fridayReminder) {
                rowLabel(
                    "leaf.fill", .green, "Friday free-ride reminder",
                    "Vinerea Verde: public transport in Cluj is free on Fridays."
                )
            }
        } header: {
            Text("Notifications")
        } footer: {
            Text(
                "Delivered when you leave home on Friday mornings, or at 7:30 if location isn't allowed."
            )
        }
    }

    // MARK: - Support

    private var supportSection: some View {
        Section {
            Button {
                open(AppLinks.reportBug(version: appVersion))
            } label: {
                rowAction(
                    rowLabel("ladybug.fill", .red, "Report a bug", "Tell us what went wrong."),
                    accessory: "chevron.right"
                )
            }
            .accessibilityHint("Opens Mail")

            linkRow(
                "questionmark.circle.fill", .blue, "Get help", "Visit the support page.",
                url: AppLinks.help
            )
        } header: {
            Text("Support")
        }
    }

    // MARK: - About

    private var aboutSection: some View {
        Section {
            LabeledContent {
                Text(appVersion).foregroundStyle(.secondary)
            } label: {
                rowLabel("info.circle.fill", .blue, "Version")
            }
            linkRow("hand.raised.fill", .green, "Privacy Policy", url: AppLinks.privacy)
            linkRow("doc.text.fill", .gray, "Terms of Service", url: AppLinks.terms)
        } header: {
            Text("About")
        }
    }

    #if DEBUG

        // MARK: - Debug

        /// Dev-only (Debug builds never ship): resets the first-run flag so the
        /// onboarding flow can be replayed repeatedly on a real device. Dismisses
        /// first so the sheet is out of the way before the overlay fades in.
        private var debugSection: some View {
            Section {
                LabeledContent {
                    Text(AppConfig.convexURL.host() ?? "unknown")
                        .foregroundStyle(.secondary)
                } label: {
                    rowLabel("server.rack", .purple, "Backend")
                }
                Button {
                    HomeInferenceService.shared.simulateFridayDeparture()
                } label: {
                    rowAction(
                        rowLabel(
                            "figure.walk.departure", .green, "Simulate Friday departure",
                            "Run the leave-home path with a synthetic visit."
                        ),
                        accessory: "chevron.right"
                    )
                }
                Button {
                    dismiss()
                    Task {
                        try? await Task.sleep(for: .milliseconds(400))
                        withAnimation(.smooth(duration: 0.5)) { onboarded = false }
                    }
                } label: {
                    rowAction(
                        rowLabel(
                            "arrow.counterclockwise.circle.fill", .orange, "Replay onboarding",
                            "Reset the first-run flow and show it again."
                        ),
                        accessory: "chevron.right"
                    )
                }
            } header: {
                Text("Debug")
            }
        }
    #endif

    // MARK: - Footer

    private var footer: some View {
        Section {
            VStack(spacing: DS.Space.xs) {
                BusuIcon(size: 54, cornerRadius: DS.Radii.badge)
                    .padding(.bottom, DS.Space.xs)
                Text("Busu Cluj")
                    .font(.headline)
                Text("Live data from Tranzy · CTP Cluj-Napoca")
                    .font(.caption)
                    .fontDesign(.default)
                    .foregroundStyle(.secondary)
                Text("© 2026 · Made in Cluj")
                    .font(.caption2)
                    .fontDesign(.default)
                    .foregroundStyle(.tertiary)
                    .padding(.top, DS.Space.xs)
            }
            .frame(maxWidth: .infinity)
            .multilineTextAlignment(.center)
            .padding(.vertical, DS.Space.l)
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
            .listRowInsets(EdgeInsets())
        }
    }

    // MARK: - Row building blocks

    /// Leading icon + title (+ optional subtitle). The shared row anatomy; titles
    /// stay rounded, the small descriptive subtitle opts out to the default font
    /// (rounded gets noisy on long captions — see design-system.md).
    private func rowLabel(
        _ icon: String, _ color: Color, _ title: LocalizedStringKey, _ subtitle: LocalizedStringKey? = nil
    ) -> some View {
        HStack(spacing: DS.Space.m) {
            Image(systemName: icon)
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(color)
                .frame(width: 26, alignment: .center)
            VStack(alignment: .leading, spacing: 1) {
                Text(title)
                    .foregroundStyle(.primary)
                if let subtitle {
                    Text(subtitle)
                        .font(.caption)
                        .fontDesign(.default)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }

    /// Wrap a `rowLabel` as a tappable action row: pushes a trailing accessory to
    /// the edge and makes the whole row hit-test. The accessory is decorative —
    /// hidden from VoiceOver, which reads the title (+ the Button's hint).
    private func rowAction(_ label: some View, accessory: String) -> some View {
        HStack(spacing: DS.Space.s) {
            label
            Spacer(minLength: DS.Space.s)
            Image(systemName: accessory)
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(.tertiary)
                .accessibilityHidden(true)
        }
        .contentShape(.rect)
    }

    /// An external-link row. Tappable when its destination is live; otherwise an
    /// honest, inert "Soon" placeholder — the site/inbox aren't up yet (see
    /// `AppLinks`), so it mirrors the Sign in / Notifications placeholder idiom
    /// rather than opening a dead domain.
    @ViewBuilder
    private func linkRow(
        _ icon: String, _ color: Color, _ title: LocalizedStringKey, _ subtitle: LocalizedStringKey? = nil,
        url: String
    ) -> some View {
        if AppLinks.linksLive {
            Button {
                open(url)
            } label: {
                rowAction(rowLabel(icon, color, title, subtitle), accessory: "arrow.up.right")
            }
            .accessibilityHint("Opens in browser")
        } else {
            HStack(spacing: DS.Space.s) {
                rowLabel(icon, color, title, subtitle)
                Spacer(minLength: DS.Space.s)
                soonPill
            }
            .accessibilityElement(children: .combine)
        }
    }

    /// Inert capsule marking a placeholder row as not-yet-live.
    private var soonPill: some View {
        Text("Soon")
            .font(.caption.weight(.semibold))
            .foregroundStyle(.secondary)
            .padding(.horizontal, DS.Space.s)
            .padding(.vertical, DS.Space.xs)
            .background(Color(.systemGray5), in: .capsule)
    }

    // MARK: - Helpers

    private func open(_ string: String) {
        guard let url = URL(string: string) else { return }
        openURL(url)
    }

    private var appVersion: String {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "—"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String
        return build.map { "\(version) (\($0))" } ?? version
    }
}

/// Pre-prompt for the leave-home upgrade: explains why Always location is worth
/// it before iOS shows its own dialog, so the system prompt never comes as a
/// surprise. Declining simply keeps the 7:30 time-only mode.
private struct LeaveHomeUpgradeSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onEnable: () -> Void

    var body: some View {
        VStack(spacing: DS.Space.m) {
            Image(systemName: "figure.walk.departure")
                .font(.system(size: 40, weight: .semibold))
                .foregroundStyle(.green)
                .padding(.top, DS.Space.xl)
            Text("Want it right when you leave home?")
                .font(.title3.weight(.bold))
                .multilineTextAlignment(.center)
            Text(
                "With Always location access, Busu learns where home is and reminds you the moment you head out on Friday, not at a fixed 7:30. Location never leaves your device."
            )
            .font(.subheadline)
            .fontDesign(.default)
            .foregroundStyle(.secondary)
            .multilineTextAlignment(.center)
            Spacer(minLength: 0)
            Button {
                onEnable()
                dismiss()
            } label: {
                Text("Allow location access")
                    .font(.title3.weight(.bold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 56)
                    .background(Color.forRouteType(0), in: .rect(cornerRadius: DS.Radii.card))
            }
            .buttonStyle(PressScaleStyle())
            Button("Not now") { dismiss() }
                .font(.subheadline.weight(.bold))
                .foregroundStyle(.secondary)
                .padding(.bottom, DS.Space.m)
        }
        .padding(.horizontal, DS.Space.xl)
        .fontDesign(.rounded)
    }
}

/// Outbound links, in one place.
private enum AppLinks {
    /// All three pages are live on busu-cluj.app (since 2026-08-04); `false`
    /// renders the rows as inert "Soon" placeholders instead.
    static let linksLive = true

    static let help = "https://busu-cluj.app/help"
    static let privacy = "https://busu-cluj.app/privacy"
    static let terms = "https://busu-cluj.app/terms"
    static let supportEmail = "crisanmihai2004@gmail.com"

    /// `mailto:` prefilled with a subject and the app version, so reports arrive
    /// with the build already attached.
    static func reportBug(version: String) -> String {
        let subject = "Busu Cluj bug report"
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
