#if DEBUG

    import SwiftUI

    /// Settings → Developer → Busu+: what the store knows, and every access
    /// state and gift end forced on demand. Purchases themselves wait for the
    /// paywall designs (BUSU-57).
    struct PlusDevView: View {
        @State private var store = PlusStore.shared
        @State private var giftEndsAt = Plus.giftEndsAt
        @State private var history = PaywallHistoryStore.load()
        @AppStorage(PlusTicketLayout.storageKey) private var ticketLayout = PlusTicketLayout.shipping

        var body: some View {
            List {
                paywallSection
                stateSection
                forceSection
                giftSection
                schedulerSection
            }
            .navigationTitle(Text(verbatim: "Busu+ paywall"))
            .navigationBarTitleDisplayMode(.inline)
        }

        private var paywallSection: some View {
            Section {
                ForEach(PaywallPreset.allCases) { preset in
                    Button {
                        PlusPaywallPresenter.present(.settings, preset: preset)
                    } label: {
                        Text(verbatim: preset.label)
                    }
                }
                Picker(selection: $ticketLayout) {
                    ForEach(PlusTicketLayout.allCases, id: \.self) {
                        Text(verbatim: $0.rawValue).tag($0)
                    }
                } label: {
                    Text(verbatim: "Ticket graphic")
                }
            } header: {
                Text(verbatim: "Paywall")
            } footer: {
                Text(verbatim: "No RevenueCat key: Continue pretends to buy and forces that access. Force access → Off undoes it.")
            }
        }

        private var stateSection: some View {
            Section {
                value("RevenueCat", store.isEnabled ? "on" : "off (no BusuRevenueCatKey)")
                value("App user id", store.appUserID ?? "none")
                value("Entitlement", store.entitlement.map(describe) ?? "none")
                value("Access", describe(store.access))
                value("Products", store.products.map { "\($0.plan.rawValue) \($0.displayPrice)" }.joined(separator: ", "))
            } header: {
                Text(verbatim: "Now")
            }
        }

        private var forceSection: some View {
            Section {
                Picker(selection: $store.forcedAccess) {
                    Text(verbatim: "Off (real state)").tag(PlusDebugOverride.Forced?.none)
                    ForEach(PlusDebugOverride.Forced.allCases, id: \.self) {
                        Text(verbatim: $0.rawValue).tag(PlusDebugOverride.Forced?.some($0))
                    }
                } label: {
                    Text(verbatim: "Force access")
                }
            } footer: {
                Text(verbatim: "Everything that reads PlusStore.access sees this state, the widgets and Live Activities too.")
            }
        }

        private var giftSection: some View {
            Section {
                value("Gift ends", giftEndsAt.formatted(date: .abbreviated, time: .shortened))
                Button { setGiftEnd(Date.now.addingTimeInterval(5 * 86400)) } label: { Text(verbatim: "Ends in 5 days") }
                Button { setGiftEnd(Date.now.addingTimeInterval(-86400)) } label: { Text(verbatim: "Ended yesterday") }
                Button { setGiftEnd(nil) } label: { Text(verbatim: "Shipping date") }
            } header: {
                Text(verbatim: "Launch gift")
            }
        }

        private var schedulerSection: some View {
            Section {
                value("Opens since a sheet", "\(history.opensSinceShown)")
                value("Next on a normal launch", nextTrigger?.rawValue ?? "nothing")
                Button {
                    history = PaywallHistory()
                    PaywallHistoryStore.save(history)
                } label: {
                    Text(verbatim: "Reset paywall history")
                }
            } header: {
                Text(verbatim: "Paywall cadence")
            }
        }

        private var nextTrigger: PaywallTrigger? {
            PaywallScheduler(giftEndsAt: giftEndsAt)
                .next(history, access: store.access, source: .normal, onboarded: true, now: .now)
        }

        private func setGiftEnd(_ date: Date?) {
            PlusDebugOverride.giftEndsAt = date
            giftEndsAt = Plus.giftEndsAt
            store.giftEndMoved()
        }

        private func value(_ label: String, _ value: String) -> some View {
            LabeledContent {
                Text(verbatim: value).textSelection(.enabled)
            } label: {
                Text(verbatim: label)
            }
        }

        private func describe(_ entitlement: PlusEntitlement) -> String {
            let until = entitlement.expiresAt.map { " until \($0.formatted(date: .abbreviated, time: .omitted))" } ?? ""
            return "\(entitlement.plan.rawValue)\(until)\(entitlement.willRenew ? ", renews" : "")\(entitlement.billingIssue ? ", billing issue" : "")"
        }

        private func describe(_ access: PlusAccess) -> String {
            switch access {
            case .lifetime: "lifetime"
            case let .subscribed(plan, until, renews, inGrace):
                "\(plan.rawValue) until \(until?.formatted(date: .abbreviated, time: .omitted) ?? "?")\(renews ? ", renews" : "")\(inGrace ? ", in grace" : "")"
            case let .gift(until): "gift until \(until.formatted(date: .abbreviated, time: .omitted))"
            case .free: "free"
            }
        }
    }

    private extension PaywallPreset {
        var label: String {
            switch self {
            case .free: "Default (no gift)"
            case .gift: "During the gift"
            case .purchasing: "Purchasing (3 s, then back)"
            case .thanksYearly: "Thank-you, yearly"
            case .thanksLifetime: "Thank-you, Lifetime"
            case .thanksLifetimeOverSubscription: "Thank-you, Lifetime over a subscription"
            }
        }
    }

#endif
