#if DEBUG

    import SwiftUI

    /// Settings → Developer → What's New: show the sheet as each reader would
    /// see it, replay the update rules, and tune the timing. The same knobs
    /// ride along on the sheet's own slider button.
    struct WhatsNewDevView: View {
        @State private var store = WhatsNewStore.shared
        @State private var debug = DebugWhatsNewTuning.shared
        @State private var shown: WhatsNewContent?

        var body: some View {
            List {
                showSection
                rulesSection
                WhatsNewTuningSections()
            }
            .navigationTitle(Text(verbatim: "What’s New"))
            .navigationBarTitleDisplayMode(.inline)
            .sheet(item: $shown) { WhatsNewSheet(content: $0) }
        }

        private var showSection: some View {
            Section {
                Button {
                    shown = sample
                } label: {
                    row("Show", sample.map { "\($0.items.count) items, \($0.version), as \(store.variant.rawValue)" })
                }
                ForEach(WhatsNewVariant.allCases, id: \.self) { variant in
                    Button {
                        debug.value.variant = variant
                        shown = sample
                    } label: {
                        row("Show as \(variant.rawValue)", nil)
                    }
                }
            } header: {
                Text(verbatim: "Show")
            } footer: {
                Text(verbatim: "Shows what an update would, else the latest release, else the four-item demo. \"Show as\" pins the copy (below, under Sheet) until you set it back to access.")
            }
        }

        private var rulesSection: some View {
            Section {
                LabeledContent {
                    Text(verbatim: store.lastSeen ?? "none")
                } label: {
                    Text(verbatim: "Last seen (this build is \(SemanticVersion.current))")
                }
                LabeledContent {
                    Text(verbatim: store.pending.map { "\($0.version), \($0.items.count) items" } ?? "nothing")
                } label: {
                    Text(verbatim: "Next map launch shows")
                }
                Button {
                    store.lastSeen = "0"
                } label: {
                    row("Simulate an update", "As if updating from before What’s New existed")
                }
                Button {
                    store.lastSeen = SemanticVersion.current.previousMinor
                } label: {
                    row("Simulate an update from the previous minor", nil)
                }
                Button {
                    store.markSeen()
                } label: {
                    row("Mark this version seen", "Like a fresh install: nothing shows")
                }
                Button {
                    store.lastSeen = nil
                    store.bootstrap(onboarded: false)
                } label: {
                    row("Replay a fresh install", "Bootstraps before onboarding: \(freshInstallShows)")
                }
            } header: {
                Text(verbatim: "Update rules")
            } footer: {
                Text(verbatim: "After simulating, close Settings: the sheet comes up once the map settles. Demo content (below) counts as this build's release.")
            }
        }

        private var sample: WhatsNewContent? {
            store.pending ?? store.latest ?? WhatsNewFeed.demo(.four).flatMap {
                WhatsNewRules.latest(in: $0, current: SemanticVersion.current, cap: WhatsNewTuning.current.itemCap)
            }
        }

        /// What a fresh install's bootstrap leaves pending: must be nothing.
        private var freshInstallShows: String {
            let seen = SemanticVersion.current
            let pending = WhatsNewRules.unseen(
                in: .bundled, lastSeen: seen, current: seen, cap: WhatsNewTuning.current.itemCap
            )
            return pending.map { "\($0.items.count) items (wrong)" } ?? "nothing (right)"
        }

        private func row(_ title: String, _ subtitle: String?) -> some View {
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: title)
                if let subtitle {
                    Text(verbatim: subtitle)
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }
        }
    }

    /// Opens the tuning panel over the sheet's lower half, so knobs move it live.
    struct WhatsNewTuningButton: View {
        @State private var showsTuning = false

        var body: some View {
            Button {
                showsTuning = true
            } label: {
                Image(systemName: "slider.horizontal.3")
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.circle)
            .tint(.secondary)
            .padding(DS.Space.l)
            .accessibilityLabel(Text(verbatim: "Tune"))
            .sheet(isPresented: $showsTuning) {
                NavigationStack {
                    List { WhatsNewTuningSections() }
                        .navigationTitle(Text(verbatim: "Tune What’s New"))
                        .navigationBarTitleDisplayMode(.inline)
                }
                .presentationDetents([.height(320), .medium, .large])
                .presentationBackgroundInteraction(.enabled(upThrough: .medium))
            }
        }
    }

    /// Every What's New knob, as list sections. Changes apply live and persist.
    struct WhatsNewTuningSections: View {
        @State private var debug = DebugWhatsNewTuning.shared

        var body: some View {
            @Bindable var debug = debug
            Section {
                Picker(selection: $debug.value.variant) {
                    Text(verbatim: "Busu+ access").tag(WhatsNewVariant?.none)
                    ForEach(WhatsNewVariant.allCases, id: \.self) { Text(verbatim: $0.rawValue).tag(Optional($0)) }
                } label: {
                    Text(verbatim: "Copy for")
                }
                .pickerStyle(.menu)
                Stepper(value: $debug.value.startItem, in: 0 ... 3) {
                    Text(verbatim: "Opens on item \(debug.value.startItem + 1)")
                }
                Stepper(value: $debug.value.itemCap, in: 1 ... 6) {
                    Text(verbatim: "At most \(debug.value.itemCap) items")
                }
                picker("Demo content", $debug.value.demo, WhatsNewDemo.allCases)
            } header: {
                Text(verbatim: "Sheet")
            }
            Section {
                slider("Tab fill", $debug.value.fillDuration, 0.5 ... 12, step: 0.1, unit: "s")
                slider("Graphic beat", $debug.value.beatAt, 0 ... 12, step: 0.1, unit: "s")
                slider("Delay after the map settles", $debug.value.showDelay, 0 ... 3, step: 0.1, unit: "s")
            } header: {
                Text(verbatim: "Motion")
            }
            Section {
                Button(role: .destructive) {
                    debug.reset()
                } label: {
                    Text(verbatim: "Reset to shipping defaults")
                }
                .disabled(debug.value == WhatsNewTuning())
            }
        }

        private func picker<Value: Hashable & RawRepresentable<String>>(
            _ title: String, _ selection: Binding<Value>, _ options: [Value]
        ) -> some View {
            Picker(selection: selection) {
                ForEach(options, id: \.self) { Text(verbatim: $0.rawValue).tag($0) }
            } label: {
                Text(verbatim: title)
            }
            .pickerStyle(.menu)
        }

        private func slider(
            _ title: String, _ value: Binding<Double>, _ range: ClosedRange<Double>, step: Double, unit: String
        ) -> some View {
            VStack(alignment: .leading, spacing: DS.Space.xs) {
                HStack {
                    Text(verbatim: title)
                    Spacer()
                    Text(verbatim: "\(value.wrappedValue.formatted(.number.precision(.fractionLength(0 ... 2)))) \(unit)")
                        .monospacedDigit()
                        .foregroundStyle(.secondary)
                        .contentTransition(.numericText(value: value.wrappedValue))
                        .animation(.snappy, value: value.wrappedValue)
                }
                Slider(value: value, in: range, step: step)
                    .tint(Color.brandAccent)
                    .accessibilityLabel(Text(verbatim: title))
            }
        }
    }

#endif
