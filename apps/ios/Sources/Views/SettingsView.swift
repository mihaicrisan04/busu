import SwiftUI

/// Settings sheet — minimal, grouped, native; the home for user preferences as
/// they grow. "Detailed bus markers" is backed by Convex (`AppSettings`);
/// appearance is device-local; sign-in and notifications are honest placeholders
/// until those features land. Add a row by dropping it into the matching section.
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @EnvironmentObject private var settings: AppSettings
    @AppStorage("appearance") private var appearance: AppAppearance = .system
    @AppStorage("onboarded") private var onboarded = false
    @State private var doneFeedback = false

    var body: some View {
        NavigationStack {
            List {
                accountSection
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
        }
    }

    // MARK: - Account

    private var accountSection: some View {
        Section {
            HStack(spacing: DS.Space.m) {
                Image(systemName: "person.crop.circle.fill")
                    .font(.system(size: 36))
                    .foregroundStyle(.white, .purple)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Sign in")
                        .font(.headline)
                    Text("Sync your settings across devices")
                        .font(.caption)
                        .fontDesign(.default)
                        .foregroundStyle(.secondary)
                }
                Spacer(minLength: DS.Space.s)
                soonPill
            }
            .padding(.vertical, DS.Space.xs)
            .accessibilityElement(children: .combine)
            .accessibilityLabel("Sign in. Coming soon — sync your settings across devices.")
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
        } footer: {
            Text("Theme is saved on this device.")
        }
    }

    // MARK: - Notifications

    private var notificationsSection: some View {
        Section {
            Toggle(isOn: .constant(false)) {
                rowLabel(
                    "bell.badge.fill", .pink, "Arrival alerts",
                    "Get a heads-up before your bus reaches the stop."
                )
            }
            .disabled(true)
        } header: {
            Text("Notifications")
        } footer: {
            Text("Coming soon.")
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
                Image(systemName: "bus.fill")
                    .font(.system(size: 24))
                    .foregroundStyle(.white)
                    .frame(width: 54, height: 54)
                    .background(.purple, in: .rect(cornerRadius: DS.Radii.badge))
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
    private func rowLabel(_ icon: String, _ color: Color, _ title: String, _ subtitle: String? = nil) -> some View {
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
        _ icon: String, _ color: Color, _ title: String, _ subtitle: String? = nil, url: String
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

/// Outbound links, in one place so they're a single edit when the real site and
/// inbox exist (the landing page is a placeholder today).
private enum AppLinks {
    /// Flip to `true` once the site + support inbox exist (one edit lights up Get
    /// help / Privacy / Terms). Until then those rows render as inert "Soon"
    /// placeholders instead of opening a dead domain. See landing-page.md.
    static let linksLive = false

    // TODO: point at the real domain / support inbox once they're live.
    static let help = "https://busu-cluj.app/help"
    static let privacy = "https://busu-cluj.app/privacy"
    static let terms = "https://busu-cluj.app/terms"
    static let supportEmail = "support@busu-cluj.app"

    /// `mailto:` prefilled with a subject and the app version, so reports arrive
    /// with the build already attached.
    static func reportBug(version: String) -> String {
        let subject = "Busu Cluj — bug report"
        let body = "\n\n—\nApp version: \(version)"
        let query = [("subject", subject), ("body", body)]
            .compactMap { key, value in
                value.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed)
                    .map { "\(key)=\($0)" }
            }
            .joined(separator: "&")
        return "mailto:\(supportEmail)?\(query)"
    }
}
