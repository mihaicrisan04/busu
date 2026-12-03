import Foundation
import Observation

/// A plan card: the store's prices, and what the yearly saves next to monthly.
struct PlusOffer: Identifiable, Equatable {
    let plan: PlusPlan
    let price: String
    /// "4,17 lei" a month, yearly only.
    let pricePerMonth: String?
    /// How much less a year costs than twelve months.
    let savingsPercent: Int?
    /// A year costs this many months, when it's that within a twentieth of a month.
    let monthsOfMonthly: Int?
    /// A month of the yearly plan in Cluj bus tickets, "≈ 1¼".
    let ticketsPerMonth: TicketCount?

    var id: PlusPlan {
        plan
    }

    /// Yearly first, as the best value, then monthly, then Lifetime.
    static func offers(from products: [PlusProduct]) -> [PlusOffer] {
        let monthly = products.first { $0.plan == .monthly }
        return [PlusPlan.yearly, .monthly, .lifetime].compactMap { plan in
            products.first { $0.plan == plan }.map { offer($0, monthly: monthly) }
        }
    }

    /// The store's offers now.
    @MainActor static var current: [PlusOffer] {
        #if DEBUG
            // DEBUG/preview fallback: the mockup prices while there's no RevenueCat key
            if !PlusStore.shared.isEnabled {
                return offers(from: PlusProduct.placeholders)
            }
        #endif
        return offers(from: PlusStore.shared.products)
    }

    /// The least Busu+ costs a month, "4,17 lei" on the yearly plan.
    @MainActor static var cheapestMonth: String? {
        let offers = current
        return offers.first { $0.plan == .yearly }?.pricePerMonth ?? offers.first { $0.plan == .monthly }?.price
    }

    private static func offer(_ product: PlusProduct, monthly: PlusProduct?) -> PlusOffer {
        guard product.plan == .yearly, let monthly, monthly.price > 0 else {
            return PlusOffer(
                plan: product.plan,
                price: product.displayPrice,
                pricePerMonth: nil,
                savingsPercent: nil,
                monthsOfMonthly: nil,
                ticketsPerMonth: nil
            )
        }
        let months = NSDecimalNumber(decimal: product.price / monthly.price).doubleValue
        let wholeMonths = months.rounded()
        let perMonth = month(ofYearly: product.price)
        return PlusOffer(
            plan: product.plan,
            price: product.displayPrice,
            pricePerMonth: product.format(perMonth),
            savingsPercent: Int((100 - months / 12 * 100).rounded()),
            // 5.4 months doesn't read "the price of 5"
            monthsOfMonthly: abs(months - wholeMonths) <= 0.05 ? Int(wholeMonths) : nil,
            ticketsPerMonth: TicketCount(perMonth: perMonth)
        )
    }

    /// A year's price over twelve months, rounded half up to the bani: 79,99 a year is 6,67 a month.
    private static func month(ofYearly yearly: Decimal) -> Decimal {
        var exact = yearly / 12
        var rounded = Decimal()
        NSDecimalRound(&rounded, &exact, 2, .plain)
        return rounded
    }
}

/// What the paywall is doing: showing plans, buying one, or saying thanks.
enum PaywallPhase: Equatable {
    case plans
    case purchasing(PlusPlan)
    /// `renewingSubscription`: Lifetime bought while a subscription still
    /// renews, which only they can turn off (BUSU-57).
    case thanks(PlusPlan, renewingSubscription: Bool = false)
}

/// A paywall state Settings → Developer opens the sheet straight into.
enum PaywallPreset: String, CaseIterable, Identifiable {
    case free, gift, purchasing, thanksYearly, thanksLifetime, thanksLifetimeOverSubscription

    var id: String {
        rawValue
    }
}

/// The Busu+ paywall's state: offers, purchase and restore, and the funnel events.
@MainActor @Observable
final class PlusPaywallModel {
    enum Notice: Identifiable {
        case purchaseFailed, purchasePending, restored, nothingToRestore
        #if DEBUG
            case restoreUnavailable
        #endif

        var id: Self {
            self
        }
    }

    let trigger: PaywallTrigger
    /// The plan card the paywall opens on.
    let openingPlan: PlusPlan
    /// The hero page it opens on.
    let openingSlide: PlusHeroSlide
    private(set) var phase: PaywallPhase = .plans
    var notice: Notice?
    private let store = PlusStore.shared
    private let preset: PaywallPreset?
    private let shownAt = Date.now

    init(
        trigger: PaywallTrigger,
        preset: PaywallPreset? = nil,
        openingPlan: PlusPlan = .yearly,
        openingSlide: PlusHeroSlide = .station
    ) {
        self.trigger = trigger
        self.openingPlan = openingPlan
        self.openingSlide = openingSlide
        self.preset = preset
        switch preset {
        case .purchasing: phase = .purchasing(.yearly)
        case .thanksYearly: phase = .thanks(.yearly)
        case .thanksLifetime: phase = .thanks(.lifetime)
        case .thanksLifetimeOverSubscription: phase = .thanks(.lifetime, renewingSubscription: true)
        case .free, .gift, nil: break
        }
    }

    var offers: [PlusOffer] {
        PlusOffer.current
    }

    /// The launch gift's last day while it's on, for the chip and the line under the plans.
    var giftLastDay: Date? {
        let end: Date? = switch preset {
        case .gift: Plus.giftEndsAt
        case .free: nil
        default: store.access.giftEndsAt
        }
        return end.map(Plus.giftLastDay(endingAt:))
    }

    /// Something is bought, so the footer offers to manage the subscription:
    /// after Lifetime too, since a yearly bought before it keeps renewing until they turn it off.
    var hasPurchase: Bool {
        store.access.hasPurchase
    }

    var isPurchasing: Bool {
        if case .purchasing = phase {
            return true
        }
        return false
    }

    func appeared() {
        Telemetry.track(.paywallShown(trigger: trigger))
        if preset == .purchasing {
            Task {
                try? await Task.sleep(for: .seconds(3))
                phase = .plans
            }
        }
    }

    func dismissed() {
        Telemetry.track(.paywallDismissed(seconds: Int(Date.now.timeIntervalSince(shownAt))))
    }

    func selected(_ plan: PlusPlan) {
        Telemetry.track(.planSelected(plan: plan))
    }

    func purchase(_ plan: PlusPlan) async {
        guard !isPurchasing else { return }
        phase = .purchasing(plan)
        let renewingSubscription = plan == .lifetime && store.access.renewsSubscription
        #if DEBUG
            if !store.isEnabled {
                try? await Task.sleep(for: .seconds(1.5))
                store.forcedAccess = .init(plan)
                phase = .thanks(plan, renewingSubscription: renewingSubscription)
                return
            }
        #endif
        switch await store.purchase(plan) {
        case .purchased:
            phase = .thanks(plan, renewingSubscription: renewingSubscription)
        case .cancelled:
            phase = .plans
        case .pending:
            phase = .plans
            notice = .purchasePending
        case .failed:
            phase = .plans
            notice = .purchaseFailed
        }
    }

    func restore() async {
        Telemetry.track(.restoreTapped)
        #if DEBUG
            if !store.isEnabled {
                notice = .restoreUnavailable
                return
            }
        #endif
        notice = await store.restore() ? .restored : .nothingToRestore
    }
}

#if DEBUG

    extension PlusProduct {
        /// DEBUG/preview fallback: the StoreKit configuration's prices, shown
        /// while there's no RevenueCat key so the paywall can be laid out and tried.
        static var placeholders: [PlusProduct] {
            func product(_ plan: PlusPlan, _ price: String) -> PlusProduct {
                let language = Locale(identifier: Bundle.main.preferredLocalizations.first ?? "en")
                let lei = { (value: Decimal) in
                    "\(value.formatted(.number.precision(.fractionLength(2)).locale(language))) lei"
                }
                let price = Decimal(string: price)!
                return PlusProduct(plan: plan, displayPrice: lei(price), price: price, format: lei)
            }
            return [product(.monthly, "9.99"), product(.yearly, "49.99"), product(.lifetime, "249.99")]
        }
    }

    extension PlusDebugOverride.Forced {
        init(_ plan: PlusPlan) {
            self = switch plan {
            case .monthly: .monthly
            case .yearly: .yearly
            case .lifetime: .lifetime
            }
        }
    }

#endif
