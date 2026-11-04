import Foundation

/// Busu+ facts the app and its widgets share (BUSU-16, BUSU-57).
enum Plus {
    /// Everyone has Busu+ until this moment, 00:00 Europe/Bucharest. Compiled
    /// in and shown, never remote (guideline 2.5.19). Placeholder until the
    /// BUSU-16 review gate; the backend's `PLUS.giftEndsAt` holds the same date.
    static let shippingGiftEndsAt: Date = {
        var components = DateComponents(year: 2027, month: 3, day: 8)
        components.timeZone = TimeZone(identifier: "Europe/Bucharest")
        return Calendar(identifier: .gregorian).date(from: components)!
    }()

    static var giftEndsAt: Date {
        #if DEBUG
            PlusDebugOverride.giftEndsAt ?? shippingGiftEndsAt
        #else
            shippingGiftEndsAt
        #endif
    }

    /// The RevenueCat entitlement every product unlocks.
    static let entitlementID = "plus"
}

enum PlusPlan: String, Codable, CaseIterable {
    case monthly, yearly, lifetime
}

/// What the store says someone bought, without any store SDK types.
struct PlusEntitlement: Codable, Equatable {
    var plan: PlusPlan
    /// When access ends, the store's grace period included. Nil for lifetime.
    var expiresAt: Date?
    var willRenew: Bool
    var billingIssue: Bool
}

/// Who has Busu+ right now. Pure: the app, the widgets and the tests compute it
/// the same way from an entitlement, a moment and the gift's end.
enum PlusAccess: Equatable {
    case lifetime
    case subscribed(plan: PlusPlan, until: Date?, renews: Bool, inGrace: Bool)
    case gift(until: Date)
    case free

    /// A purchase shows through the gift; a lapsed one falls back to it.
    init(entitlement: PlusEntitlement?, now: Date = .now, giftEndsAt: Date = Plus.giftEndsAt) {
        switch entitlement {
        case let entitlement? where entitlement.plan == .lifetime:
            self = .lifetime
        case let entitlement? where entitlement.expiresAt.map { $0 > now } ?? true:
            self = .subscribed(
                plan: entitlement.plan,
                until: entitlement.expiresAt,
                renews: entitlement.willRenew,
                inGrace: entitlement.billingIssue
            )
        default:
            self = now < giftEndsAt ? .gift(until: giftEndsAt) : .free
        }
    }

    /// Busu+ features are on.
    var isEntitled: Bool {
        self != .free
    }

    /// Paid for, gift or not: paywalls stay away.
    var hasPurchase: Bool {
        switch self {
        case .lifetime, .subscribed: true
        case .gift, .free: false
        }
    }

    /// The `plus_access` analytics value: free, gift, monthly, yearly or lifetime.
    var analyticsValue: String {
        switch self {
        case .lifetime: PlusPlan.lifetime.rawValue
        case let .subscribed(plan, _, _, _): plan.rawValue
        case .gift: "gift"
        case .free: "free"
        }
    }
}

/// The last known entitlement, kept in the App Group so offline launches and
/// the widgets read the same answer without the store SDK.
enum PlusMirror {
    private static let key = "plus.entitlement"

    private static var defaults: UserDefaults? {
        (Bundle.main.object(forInfoDictionaryKey: "BusuAppGroup") as? String)
            .flatMap { $0.isEmpty ? nil : UserDefaults(suiteName: $0) }
    }

    static func load() -> PlusEntitlement? {
        defaults?.data(forKey: key).flatMap { try? JSONDecoder().decode(PlusEntitlement.self, from: $0) }
    }

    static func save(_ entitlement: PlusEntitlement?) {
        if let entitlement, let data = try? JSONEncoder().encode(entitlement) {
            defaults?.set(data, forKey: key)
        } else {
            defaults?.removeObject(forKey: key)
        }
    }
}

#if DEBUG

    /// Settings → Developer → Busu+: a forced access state and an earlier or
    /// later gift end, so every state can be looked at on a device.
    enum PlusDebugOverride {
        enum Forced: String, CaseIterable {
            case free, gift, monthly, yearly, lifetime, billingIssue

            func access(now: Date = .now) -> PlusAccess {
                let inAMonth = now.addingTimeInterval(30 * 86400)
                return switch self {
                case .free: .free
                case .gift: .gift(until: Plus.giftEndsAt)
                case .monthly: .subscribed(plan: .monthly, until: inAMonth, renews: true, inGrace: false)
                case .yearly: .subscribed(plan: .yearly, until: inAMonth, renews: true, inGrace: false)
                case .lifetime: .lifetime
                case .billingIssue: .subscribed(plan: .yearly, until: inAMonth, renews: false, inGrace: true)
                }
            }
        }

        private static let forcedKey = "debug.plus.forced"
        private static let giftEndsAtKey = "debug.plus.giftEndsAt"

        static var forced: Forced? {
            get { UserDefaults.standard.string(forKey: forcedKey).flatMap(Forced.init(rawValue:)) }
            set { UserDefaults.standard.set(newValue?.rawValue, forKey: forcedKey) }
        }

        static var giftEndsAt: Date? {
            get { UserDefaults.standard.object(forKey: giftEndsAtKey) as? Date }
            set { UserDefaults.standard.set(newValue, forKey: giftEndsAtKey) }
        }
    }

#endif
