import SwiftUI

/// Settings scaffold. The appearance picker works locally now; everything else
/// is an honest, clearly-disabled placeholder until the backend-preferences +
/// Clerk-auth plans land.
struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var settings: AppSettings
    @AppStorage("appearance") private var appearance: AppAppearance = .system
    @State private var doneFeedback = false

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button(action: {}) {
                        HStack(spacing: 12) {
                            Image(systemName: "person.crop.circle")
                                .font(.title)
                                .foregroundStyle(.secondary)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Sign in")
                                    .foregroundStyle(.primary)
                                Text("Sync favorites & preferences across devices")
                                    .font(.caption)
                                    .fontDesign(.default)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text("Soon")
                                .font(.caption)
                                .foregroundStyle(.tertiary)
                        }
                    }
                    .disabled(true)
                } header: {
                    Text("Account")
                }

                Section("Appearance") {
                    Picker("Theme", selection: $appearance) {
                        ForEach(AppAppearance.allCases) { Text($0.label).tag($0) }
                    }
                }

                Section {
                    Toggle("Detailed bus markers", isOn: $settings.detailedPins)
                } header: {
                    Text("Map")
                } footer: {
                    Text("Show the vehicle type and line number on each bus, instead of just the number.")
                }

                Section {
                    Toggle("Show vehicle numbers", isOn: .constant(false))
                    Toggle("Show stops on map", isOn: .constant(true))
                } footer: {
                    Text("Coming soon.")
                }
                .disabled(true)

                Section {
                    Toggle("Arrival alerts", isOn: .constant(false))
                } header: {
                    Text("Notifications")
                } footer: {
                    Text("Coming soon.")
                }
                .disabled(true)

                Section {
                    LabeledContent("Version", value: appVersion)
                    LabeledContent("Data", value: "Tranzy · CTP Cluj")
                } header: {
                    Text("About")
                } footer: {
                    Text("Live data from the Tranzy API; timetables from CTP Cluj-Napoca.")
                }
            }
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        doneFeedback.toggle()
                        dismiss()
                    }
                }
            }
            .sensoryFeedback(.impact, trigger: doneFeedback)
        }
    }

    private var appVersion: String {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "—"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String
        return build.map { "\(version) (\($0))" } ?? version
    }
}
