import SwiftUI

/// Vinerea Verde: the Friday green and the reminder, the one notification Busu
/// sends. A grouped list like the rest of Settings: a stamped hero, the green
/// on/off, the reminder on/off, when it is sent, and the privacy promise. Owns the enable flow: system
/// authorization, the 7:30 fallback, and the leave-home upgrade to Always
/// location (pre-prompted by `LeaveHomeUpgradeSheet`).
struct NotificationSettingsView: View {
    @AppStorage(NotificationService.enabledKey) private var fridayReminder = false
    @State private var showLeaveHomeUpgrade = false
    @State private var notificationsDenied = false
    @State private var leavesHome = HomeInferenceService.shared.hasAlwaysAuthorization
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.openURL) private var openURL

    var body: some View {
        List {
            hero
            greenSection
            reminderSection
            modesSection
        }
        .listStyle(.grouped)
        .scrollContentBackground(.hidden)
        .toolbarTopFade()
        .background(Color(.systemGroupedBackground))
        .navigationTitle("Vinerea Verde")
        .navigationBarTitleDisplayMode(.inline)
        // sheet/onChange attach to the list: on a nested view the presentation
        // collapses when the content re-renders
        .onChange(of: BrandTheme.shared.greenOnFridays) { _, on in
            Telemetry.track(.settingChanged(name: "green_on_fridays", value: String(on)))
        }
        .onChange(of: fridayReminder) { _, enabled in
            Telemetry.track(.fridayReminderToggled(enabled: enabled))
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
                        notificationsDenied = true
                    }
                } else {
                    NotificationService.cancelFridayFallback()
                    HomeInferenceService.shared.stop()
                }
            }
        }
        // permissions can change in iOS Settings while this page is open
        .task(id: scenePhase) {
            if scenePhase == .active {
                notificationsDenied = await NotificationService.isDenied()
                leavesHome = HomeInferenceService.shared.hasAlwaysAuthorization
            }
        }
        .sheet(isPresented: $showLeaveHomeUpgrade, onDismiss: {
            leavesHome = HomeInferenceService.shared.hasAlwaysAuthorization
        }) {
            LeaveHomeUpgradeSheet {
                HomeInferenceService.shared.requestAlwaysAuthorization()
                HomeInferenceService.shared.start()
            }
            .presentationDetents([.medium])
            // the explainer always leads to the system prompt (App Review 5.1.1(iv))
            .interactiveDismissDisabled()
        }
    }

    private var hero: some View {
        Section {
            VStack(spacing: DS.Space.m) {
                StampedIllustration(image: StatusIllustration.friday.image, size: 96)
                    .accessibilityHidden(true)
                VStack(spacing: DS.Space.xs) {
                    Text("Free rides every Friday")
                        .font(.title2.weight(.bold))
                    Text("Buses, trams and trolleybuses in Cluj are free on Fridays.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, DS.Space.l)
            .listRowInsets(EdgeInsets())
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
        }
        .listSectionSeparator(.hidden)
    }

    private var greenSection: some View {
        @Bindable var theme = BrandTheme.shared
        return Section {
            Toggle(isOn: $theme.greenOnFridays) {
                SettingsRowLabel(icon: "paintpalette.fill", title: "Green on Fridays", subtitle: "Busu turns green all Friday")
            }
            .tint(Color.forRouteType(11))
            .settingsRow()
        } header: {
            Text("Appearance")
        }
    }

    private var reminderSection: some View {
        Section {
            Toggle(isOn: $fridayReminder) {
                SettingsRowLabel(icon: "leaf.fill", title: "Friday reminder", subtitle: "A nudge before you head out")
            }
            .tint(Color.forRouteType(11))
            .settingsRow()
            if notificationsDenied {
                Button {
                    if let url = URL(string: UIApplication.openNotificationSettingsURLString) {
                        openURL(url)
                    }
                } label: {
                    SettingsRowLabel(
                        icon: "bell.slash.fill", title: "Open Settings",
                        subtitle: "Notifications are off for Busu. Turn them on in Settings to get the reminder."
                    )
                }
                .settingsRow()
            }
        } header: {
            Text("Reminder")
        }
    }

    /// When the reminder is sent, as a status rather than a choice, plus the one
    /// way to the better mode while Always location access is missing.
    private var modesSection: some View {
        Section {
            LabeledContent {
                Text(leavesHome ? "When you leave home" : "At 7:30")
            } label: {
                SettingsRowLabel(icon: leavesHome ? "house.fill" : "clock.fill", title: "Sent")
            }
            .settingsRow()
            if !leavesHome {
                Button {
                    showLeaveHomeUpgrade = true
                } label: {
                    HStack {
                        SettingsRowLabel(
                            icon: "house.fill", title: "Remind me when I leave home", tint: .forRouteType(11)
                        )
                        Spacer(minLength: DS.Space.s)
                        Image(systemName: "chevron.right")
                            .font(.footnote.weight(.semibold))
                            .foregroundStyle(.tertiary)
                            .accessibilityHidden(true)
                    }
                    .contentShape(.rect)
                }
                .settingsRow()
            }
        } header: {
            Text("How I remind you")
        } footer: {
            HStack(alignment: .firstTextBaseline, spacing: DS.Space.s) {
                Image(systemName: "checkmark.shield.fill")
                Text(
                    "Location stays on your phone. With Always location access, Busu learns where home is from your visits, on this device only. Nothing is uploaded."
                )
            }
            .padding(.top, DS.Space.xs)
        }
        .disabled(!fridayReminder)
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
            Text("Right when you leave home")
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
                Text("Continue")
                    .font(.title3.weight(.bold))
                    .foregroundStyle(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 56)
                    .background(Color.forRouteType(0), in: .rect(cornerRadius: DS.Radii.card))
            }
            .buttonStyle(PressScaleStyle())
            .padding(.bottom, DS.Space.m)
        }
        .padding(.horizontal, DS.Space.xl)
        .fontDesign(.rounded)
    }
}
