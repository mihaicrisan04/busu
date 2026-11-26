@testable import Busu
import Foundation
import Testing
import UIKit

struct AppIconTests {
    private let gift = PlusAccess.gift(until: Date(timeIntervalSince1970: 1_800_000_000))
    private let monthly = PlusAccess.subscribed(plan: .monthly, until: nil, renews: true, inGrace: false)
    private let yearly = PlusAccess.subscribed(plan: .yearly, until: nil, renews: true, inGrace: false)
    private let inGrace = PlusAccess.subscribed(plan: .yearly, until: nil, renews: false, inGrace: true)

    @Test func purpleIsEveryones() {
        for access in [.free, gift, monthly, yearly, .lifetime] {
            #expect(AppIcon.purple.isUnlocked(by: access))
        }
    }

    @Test func darkAndGreenComeWithBusuPlusTheGiftIncluded() {
        for icon in [AppIcon.dark, .green] {
            for access in [gift, monthly, yearly, .lifetime] {
                #expect(icon.isUnlocked(by: access))
            }
            #expect(!icon.isUnlocked(by: .free))
        }
    }

    @Test func goldIsOnlyForLifetime() {
        #expect(AppIcon.gold.isUnlocked(by: .lifetime))
        for access in [.free, gift, monthly, yearly] {
            #expect(!AppIcon.gold.isUnlocked(by: access))
        }
    }

    @Test func aBusuPlusIconGoesBackToPurpleWhenAccessEnds() {
        #expect(AppIcon.dark.kept(with: gift) == .dark)
        #expect(AppIcon.green.kept(with: yearly) == .green)
        #expect(AppIcon.dark.kept(with: .free) == .purple)
        #expect(AppIcon.green.kept(with: .free) == .purple)
        #expect(AppIcon.purple.kept(with: .free) == .purple)
    }

    @Test func aBillingProblemKeepsTheIcon() {
        #expect(AppIcon.dark.kept(with: inGrace) == .dark)
    }

    @Test func goldGoesBackToPurpleWithoutLifetime() {
        #expect(AppIcon.gold.kept(with: .lifetime) == .gold)
        for access in [.free, gift, monthly, yearly] {
            #expect(AppIcon.gold.kept(with: access) == .purple)
        }
    }

    @Test func thePaywallOpensOnThePlanThatUnlocksTheIcon() {
        #expect(AppIcon.gold.unlockingPlan == .lifetime)
        #expect(AppIcon.dark.unlockingPlan == .yearly)
        #expect(AppIcon.green.unlockingPlan == .yearly)
    }

    @Test func theSystemsIconNameMapsBackToAnIcon() {
        #expect(AppIcon.named(nil) == .purple)
        #expect(AppIcon.named("AppIconGold") == .gold)
        #expect(AppIcon.named("AnIconFromAnOlderBuild") == .purple)
    }

    @Test func everyIconIsListedOnceAndOnlyTheStandardOneIsTheBuildsOwn() {
        #expect(Set(AppIcon.all.map(\.id)).count == AppIcon.all.count)
        #expect(AppIcon.all.filter { $0.alternateName == nil } == [.standard])
        #expect(AppIcon.standard.audience == .everyone)
    }

    /// An icon added to `AppIcon.all` also needs its icon set in `project.yml`
    /// and its preview in the asset catalog.
    @Test func everyIconShipsInTheBundle() {
        let icons = Bundle.main.object(forInfoDictionaryKey: "CFBundleIcons") as? [String: Any]
        let alternates = icons?["CFBundleAlternateIcons"] as? [String: Any] ?? [:]
        #expect(Set(alternates.keys) == Set(AppIcon.all.compactMap(\.alternateName)))
        for icon in AppIcon.all {
            #expect(UIImage(named: icon.preview) != nil, "\(icon.preview) is missing")
        }
    }
}

// MARK: - The store

@MainActor
struct AppIconStoreTests {
    private func store(wearing icon: AppIcon, access: PlusAccess?) -> AppIconStore {
        AppIconStore(systemIcon: icon.alternateName, setSystemIcon: { _ in }, confirmedAccess: { access })
    }

    @Test func aLostSubscriptionPutsThePurpleIconBack() async {
        let store = store(wearing: .dark, access: .free)
        await store.reconcile()
        #expect(store.current == .purple)
    }

    @Test func anUnreachableStoreKeepsTheIcon() async {
        let store = store(wearing: .dark, access: nil)
        await store.reconcile()
        #expect(store.current == .dark)
    }

    @Test func aSubscriberKeepsTheIcon() async {
        let monthly = PlusAccess.subscribed(plan: .monthly, until: nil, renews: true, inGrace: false)
        let store = store(wearing: .green, access: monthly)
        await store.reconcile()
        #expect(store.current == .green)
    }

    @Test func aFailedSwitchLeavesTheIconAsItWas() async {
        struct Refused: Error {}
        let store = AppIconStore(
            systemIcon: nil, setSystemIcon: { _ in throw Refused() }, confirmedAccess: { .lifetime }
        )
        await store.select(.gold)
        #expect(store.current == .purple)
    }
}
