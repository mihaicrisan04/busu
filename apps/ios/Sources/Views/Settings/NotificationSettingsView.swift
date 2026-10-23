import SwiftUI

/// Vinerea Verde reminder — the one notification Busu sends. Owns the enable
/// flow: system authorization, the 7:30 fallback, and the leave-home upgrade
/// to Always location (pre-prompted by `LeaveHomeUpgradeSheet`).
struct NotificationSettingsView: View {
    @AppStorage(NotificationService.enabledKey) private var fridayReminder = false
    @State private var showLeaveHomeUpgrade = false
    @State private var notificationsDenied = false
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.openURL) private var openURL

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: DS.Space.l) {
                VStack(alignment: .leading, spacing: DS.Space.xs) {
                    Text("Free rides every Friday")
                        .font(.title.weight(.bold))
                    Text(
                        "Buses, trams and trolleybuses in Cluj are free on Fridays. Turn on the reminder and I'll nudge you before you head out."
                    )
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                }
                reminderCard
                if notificationsDenied {
                    deniedNote
                }
            }
            .padding(.horizontal, DS.Space.l)
            .padding(.top, DS.Space.s)
        }
        .toolbarTopFade()
        .safeAreaInset(edge: .bottom) {
            privacyNote
                .padding(.horizontal, DS.Space.l)
                .padding(.bottom, DS.Space.s)
        }
        .background(Color(.systemGroupedBackground))
        .navigationTitle("Vinerea Verde")
        .navigationBarTitleDisplayMode(.inline)
        // sheet/onChange attach to the scroll view — on a nested view the
        // presentation collapses when the content re-renders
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
        // permission can change in iOS Settings while this page is open
        .task(id: scenePhase) {
            if scenePhase == .active {
                notificationsDenied = await NotificationService.isDenied()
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

    private var reminderCard: some View {
        Toggle(isOn: $fridayReminder) {
            VStack(alignment: .leading, spacing: DS.Space.xs) {
                HStack(spacing: DS.Space.s) {
                    Image(systemName: "leaf.fill")
                        .foregroundStyle(.green)
                    Text("Friday reminder")
                        .fontWeight(.semibold)
                }
                Text("Delivered when you leave home on Friday mornings, or at 7:30 without Always location access.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .tint(Color.forRouteType(11))
        .padding(DS.Space.card)
        .background(Color(.secondarySystemGroupedBackground), in: .rect(cornerRadius: DS.Radii.card))
    }

    private var deniedNote: some View {
        HStack(alignment: .top, spacing: DS.Space.m) {
            Image(systemName: "bell.slash.fill")
                .foregroundStyle(.secondary)
            VStack(alignment: .leading, spacing: DS.Space.s) {
                Text("Notifications are off for Busu. Turn them on in Settings to get the reminder.")
                    .foregroundStyle(.secondary)
                Button("Open Settings") {
                    if let url = URL(string: UIApplication.openNotificationSettingsURLString) {
                        openURL(url)
                    }
                }
                .fontWeight(.semibold)
            }
        }
        .font(.footnote)
        .padding(DS.Space.card)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemGroupedBackground), in: .rect(cornerRadius: DS.Radii.card))
    }

    private var privacyNote: some View {
        HStack(alignment: .top, spacing: DS.Space.m) {
            Image(systemName: "checkmark.shield.fill")
                .foregroundStyle(.green)
            VStack(alignment: .leading, spacing: 2) {
                Text("Location stays on your phone")
                    .fontWeight(.semibold)
                    .foregroundStyle(.green)
                Text(
                    "With Always location access, Busu learns where home is from your visits, on this device only. Nothing is uploaded."
                )
                .foregroundStyle(.secondary)
            }
        }
        .font(.footnote)
        .padding(DS.Space.card)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.green.opacity(0.1), in: .rect(cornerRadius: DS.Radii.card))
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
