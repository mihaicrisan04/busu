import Foundation
import Observation
import RevenueCat
import WidgetKit

/// A Busu+ option as the paywall shows it, with the store's own price.
struct PlusProduct: Identifiable, Equatable {
    let plan: PlusPlan
    let displayPrice: String
    let price: Decimal
    /// "4,17 lei" for a subscription, in the store's own format.
    let pricePerMonth: String?
    var id: PlusPlan {
        plan
    }
}

/// Busu+ purchases through RevenueCat (BUSU-57). The only file that imports
/// RevenueCat, so swapping to StoreKit 2 stays a one-file change. Without a
/// `BusuRevenueCatKey` the store stays off and access follows the gift alone.
@MainActor @Observable
final class PlusStore {
    static let shared = PlusStore()

    enum PurchaseOutcome {
        case purchased, cancelled, pending, failed
    }

    /// RevenueCat is configured.
    private(set) var isEnabled = false
    private(set) var entitlement: PlusEntitlement? = PlusMirror.load()
    private(set) var products: [PlusProduct] = []
    private var packages: [PlusPlan: Package] = [:]

    #if DEBUG
        /// Settings → Developer → Busu+, and the paywall's pretend purchases
        /// while there's no RevenueCat key.
        var forcedAccess = PlusDebugOverride.forced {
            didSet {
                PlusDebugOverride.forced = forcedAccess
                Telemetry.register(plusAccess: access)
            }
        }
    #endif

    private init() {}

    var access: PlusAccess {
        #if DEBUG
            if let forcedAccess {
                return forcedAccess.access()
            }
        #endif
        return PlusAccess(entitlement: entitlement)
    }

    /// RevenueCat's anonymous id, for the backend's Busu+ checks (BUSU-98).
    var appUserID: String? {
        isEnabled ? Purchases.shared.appUserID : nil
    }

    func start() {
        Telemetry.register(plusAccess: access)
        guard let key = AppConfig.revenueCatKey, !isEnabled else { return }
        Purchases.logLevel = .warn
        Purchases.configure(withAPIKey: key)
        isEnabled = true
        linkAnalytics(Telemetry.analyticsID)
        Task {
            for await info in Purchases.shared.customerInfoStream {
                apply(info)
            }
        }
        Task { await loadProducts() }
    }

    func loadProducts() async {
        guard isEnabled, let offering = try? await Purchases.shared.offerings().current else { return }
        var packages: [PlusPlan: Package] = [:]
        for package in offering.availablePackages {
            if let plan = Self.plan(of: package) {
                packages[plan] = package
            }
        }
        self.packages = packages
        products = PlusPlan.allCases.compactMap { plan in
            packages[plan].map {
                PlusProduct(
                    plan: plan,
                    displayPrice: $0.storeProduct.localizedPriceString,
                    price: $0.storeProduct.price,
                    pricePerMonth: $0.storeProduct.localizedPricePerMonth
                )
            }
        }
    }

    func purchase(_ plan: PlusPlan) async -> PurchaseOutcome {
        guard let package = packages[plan] else { return .failed }
        let duringGift = if case .gift = access {
            true
        } else {
            false
        }
        Telemetry.track(.purchaseStarted(plan: plan, duringGift: duringGift))
        do {
            let result = try await Purchases.shared.purchase(package: package)
            apply(result.customerInfo)
            if result.userCancelled {
                Telemetry.track(.purchaseCancelled(plan: plan, duringGift: duringGift))
                return .cancelled
            }
            Telemetry.track(.purchaseCompleted(plan: plan, duringGift: duringGift))
            return .purchased
        } catch ErrorCode.paymentPendingError {
            return .pending
        } catch ErrorCode.purchaseCancelledError {
            Telemetry.track(.purchaseCancelled(plan: plan, duringGift: duringGift))
            return .cancelled
        } catch {
            Telemetry.track(.purchaseFailed(plan: plan, duringGift: duringGift))
            return .failed
        }
    }

    /// True when the restore found Busu+.
    func restore() async -> Bool {
        guard isEnabled, let info = try? await Purchases.shared.restorePurchases() else { return false }
        apply(info)
        let restored = entitlement != nil
        if restored {
            Telemetry.track(.restoreSucceeded)
        }
        return restored
    }

    /// Access as the store reports it right now; nil when the store can't be
    /// reached, so nothing is taken away on the saved copy alone.
    func confirmedAccess() async -> PlusAccess? {
        #if DEBUG
            if forcedAccess != nil {
                return access
            }
        #endif
        guard isEnabled else { return access }
        guard let info = try? await Purchases.shared.customerInfo(fetchPolicy: .fetchCurrent) else { return nil }
        apply(info)
        return access
    }

    /// Ties RevenueCat's lifecycle events to the PostHog install only while
    /// analytics consent is on; nil clears the link.
    func linkAnalytics(_ distinctID: String?) {
        guard isEnabled else { return }
        Purchases.shared.attribution.setAttributes(["$posthogUserId": distinctID ?? ""])
    }

    private func apply(_ info: CustomerInfo) {
        let next = Self.entitlement(from: info.entitlements[Plus.entitlementID])
        guard next != entitlement else { return }
        entitlement = next
        PlusMirror.save(next)
        Telemetry.register(plusAccess: access)
        WidgetCenter.shared.reloadAllTimelines()
    }

    private static func entitlement(from info: EntitlementInfo?) -> PlusEntitlement? {
        guard let info, info.isActive else { return nil }
        let plan: PlusPlan = switch info.productIdentifier {
        case _ where info.expirationDate == nil: .lifetime
        case let id where id.hasSuffix("yearly"): .yearly
        default: .monthly
        }
        return PlusEntitlement(
            plan: plan,
            expiresAt: info.expirationDate,
            willRenew: info.willRenew,
            billingIssue: info.billingIssueDetectedAt != nil
        )
    }

    private static func plan(of package: Package) -> PlusPlan? {
        switch package.packageType {
        case .annual: .yearly
        case .monthly: .monthly
        case .lifetime: .lifetime
        default: nil
        }
    }
}
