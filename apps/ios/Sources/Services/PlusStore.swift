import Foundation
import Observation
import RevenueCat
import WidgetKit

/// A Busu+ option as the paywall shows it, with the store's own price.
struct PlusProduct: Identifiable {
    let plan: PlusPlan
    let displayPrice: String
    let price: Decimal
    /// Words another amount the way the store words this price, "4,17 lei";
    /// nil when the store gave no format.
    let format: (Decimal) -> String?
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
                accessChanged()
            }
        }

        /// Settings → Developer moved the gift's end.
        func giftEndMoved() {
            accessChanged()
        }
    #endif

    /// Bumped when access changes by itself (the gift ending, a subscription
    /// running out), so whatever reads `access` redraws right then.
    private var accessTick = 0
    @ObservationIgnored private var nextChange: Task<Void, Never>?

    private init() {}

    var access: PlusAccess {
        _ = accessTick
        return gate.access(at: .now)
    }

    /// Busu+ is off and nothing bought is on record. A purchase that only
    /// looks lapsed may be a renewal on its way: see `isLockConfirmed`.
    var isLocked: Bool {
        _ = accessTick
        return gate.isSurelyLocked(at: .now)
    }

    private var gate: PlusGate {
        #if DEBUG
            PlusGate(entitlement: entitlement, forced: forcedAccess)
        #else
            PlusGate(entitlement: entitlement)
        #endif
    }

    /// RevenueCat's anonymous id, for the backend's Busu+ checks (BUSU-98).
    var appUserID: String? {
        isEnabled ? Purchases.shared.appUserID : nil
    }

    /// When access next changes by itself, if it does.
    var nextAccessChange: Date? {
        gate.nextChange(after: .now)
    }

    func start() {
        Telemetry.register(plusAccess: access)
        scheduleNextChange()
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
            packages[plan].map { Self.product(plan, $0.storeProduct) }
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

    /// Busu+ is off, and for someone who bought it the store agrees: nothing
    /// is taken away on the saved copy alone.
    func isLockConfirmed() async -> Bool {
        if isLocked {
            return true
        }
        guard !access.isEntitled else { return false }
        return await confirmedAccess().map { !$0.isEntitled } ?? false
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
        accessChanged()
    }

    private func accessChanged() {
        accessTick += 1
        Telemetry.register(plusAccess: access)
        WidgetCenter.shared.reloadAllTimelines()
        scheduleNextChange()
    }

    /// Past due while Busu was suspended, it fires as soon as Busu is back.
    private func scheduleNextChange() {
        nextChange?.cancel()
        guard let date = nextAccessChange else { return }
        nextChange = Task { [weak self] in
            try? await Task.sleep(for: .seconds(max(0, date.timeIntervalSinceNow)))
            guard !Task.isCancelled else { return }
            self?.accessChanged()
        }
    }

    private static func entitlement(from info: EntitlementInfo?) -> PlusEntitlement? {
        guard let info, info.isActive else { return nil }
        let plan: PlusPlan = info.expirationDate == nil ? .lifetime : PlusPlan(productID: info.productIdentifier) ?? .monthly
        return PlusEntitlement(
            plan: plan,
            expiresAt: info.expirationDate,
            willRenew: info.willRenew,
            billingIssue: info.billingIssueDetectedAt != nil
        )
    }

    /// Not RevenueCat's `localizedPricePerMonth`, which rounds 6,6658 down to 6,66:
    /// `PlusOffer` rounds the month half up, like Android.
    private static func product(_ plan: PlusPlan, _ product: StoreProduct) -> PlusProduct {
        PlusProduct(
            plan: plan,
            displayPrice: product.localizedPriceString,
            price: product.price,
            format: { product.priceFormatter?.string(from: $0 as NSDecimalNumber) }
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
