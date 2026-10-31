#if DEBUG

    import SwiftUI

    /// Settings → Developer → What's New: show the sheet, replay the update
    /// rules, and tune every knob of the look. The same knobs ride along on the
    /// sheet's own slider button.
    struct WhatsNewDevView: View {
        @State private var store = WhatsNewStore.shared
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
                ForEach(WhatsNewStamp.allCases, id: \.self) { stamp in
                    Button {
                        DebugWhatsNewTuning.shared.value.stamp = stamp
                        shown = sample
                    } label: {
                        row("Show with the \(stamp.rawValue) stamp", sample.map { "\($0.items.count) items, \($0.version)" })
                    }
                }
            } header: {
                Text(verbatim: "Show")
            } footer: {
                Text(verbatim: "Shows what an update would, else the latest release, else the four-item demo. Tap the slider button on the sheet to tune it live.")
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

    /// Every What's New knob, as list sections. Changes apply live and persist.
    struct WhatsNewTuningSections: View {
        @State private var debug = DebugWhatsNewTuning.shared

        var body: some View {
            @Bindable var debug = debug
            Section {
                picker("Stamp", $debug.value.stamp, WhatsNewStamp.allCases)
                picker("Tone", $debug.value.tone, StampTone.allCases)
                picker("Version on the stamp", $debug.value.versionStyle, WhatsNewTuning.VersionStyle.allCases)
                slider("Size", $debug.value.heroSize, 80 ... 240, step: 5, unit: "pt")
            } header: {
                Text(verbatim: "Hero")
            }
            Section {
                picker("Icons", $debug.value.icons, WhatsNewTuning.IconStyle.allCases)
                slider("Icon size", $debug.value.iconSize, 18 ... 48, step: 1, unit: "pt")
                Stepper(value: $debug.value.itemCap, in: 1 ... 6) {
                    Text(verbatim: "At most \(debug.value.itemCap) items")
                }
                picker("Demo content", $debug.value.demo, WhatsNewDemo.allCases)
            } header: {
                Text(verbatim: "Rows")
            }
            Section {
                Toggle(isOn: $debug.value.reveal) { Text(verbatim: "Reveal on appear") }
                    .tint(Color.forRouteType(11))
                slider("Row stagger", $debug.value.stagger, 0 ... 0.2, step: 0.01, unit: "s")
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
                    .tint(Color.forRouteType(11))
                    .accessibilityLabel(Text(verbatim: title))
            }
        }
    }

#endif
