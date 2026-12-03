import Foundation

/// Busu+ facts the app and its widgets share (BUSU-16, BUSU-57).
enum Plus {
    /// Everyone has Busu+ through 8 March 2027: it ends at 9 March, 00:00
    /// Europe/Bucharest. Compiled in and shown, never remote (guideline 2.5.19).
    static let shippingGiftEndsAt: Date = {
        var components = DateComponents(year: 2027, month: 3, day: 9)
        components.timeZone = City.timeZone
        return Calendar(identifier: .gregorian).date(from: components)!
    }()

    static var giftEndsAt: Date {
        #if DEBUG
            PlusDebugOverride.giftEndsAt ?? shippingGiftEndsAt
        #else
            shippingGiftEndsAt
        #endif
    }

    /// The day a gift ending at `end` is last on, the one every gift date shows:
    /// a gift ending at 00:00 on 9 March reads "until 8 March".
    static func giftLastDay(endingAt end: Date) -> Date {
        end.addingTimeInterval(-1)
    }

    /// The RevenueCat entitlement every product unlocks.
    static let entitlementID = "plus"

    /// The App Group's defaults, so the app and its widgets read the same Busu+ state.
    static let defaults: UserDefaults? = (Bundle.main.object(forInfoDictionaryKey: "BusuAppGroup") as? String)
        .flatMap { $0.isEmpty ? nil : UserDefaults(suiteName: $0) }
}

enum PlusPlan: String, Codable, CaseIterable {
    case monthly, yearly, lifetime

    /// The plan a store product sells: `com.mihaicrisan.busucluj.yearly` is yearly.
    init?(productID: String) {
        guard let plan = Self.allCases.first(where: { productID.hasSuffix($0.rawValue) }) else { return nil }
        self = plan
    }
}

/// What the store says someone bought, without any store SDK types.
struct PlusEntitlement: Codable, Equatable {
    var plan: PlusPlan
    /// When access ends, the store's grace period included. Nil for lifetime.
    var expiresAt: Date?
    var willRenew: Bool
    var billingIssue: Bool

    /// Not run out at `date`; lifetime never does.
    func isActive(at date: Date) -> Bool {
        expiresAt.map { $0 > date } ?? true
    }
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
        case let entitlement? where entitlement.isActive(at: now):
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

    /// The gift's end while access is the gift, nil in every other state.
    var giftEndsAt: Date? {
        if case let .gift(until) = self {
            return until
        }
        return nil
    }

    /// A subscription that bills again when it runs out.
    var renewsSubscription: Bool {
        if case .subscribed(_, _, renews: true, _) = self {
            return true
        }
        return false
    }

    /// Paid for, gift or not: paywalls stay away.
    var hasPurchase: Bool {
        switch self {
        case .lifetime, .subscribed: true
        case .gift, .free: false
        }
    }

    /// The next moment access changes by itself after `now`: the gift ending
    /// or a subscription running out. Nil when nothing is due to change.
    static func nextChange(entitlement: PlusEntitlement?, after now: Date, giftEndsAt: Date = Plus.giftEndsAt) -> Date? {
        let access = { PlusAccess(entitlement: entitlement, now: $0, giftEndsAt: giftEndsAt) }
        let current = access(now)
        return [giftEndsAt, entitlement?.expiresAt].compactMap(\.self).filter { $0 > now }.sorted()
            .first { access($0) != current }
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

    static func load() -> PlusEntitlement? {
        Plus.defaults?.data(forKey: key).flatMap { try? JSONDecoder().decode(PlusEntitlement.self, from: $0) }
    }

    static func save(_ entitlement: PlusEntitlement?) {
        if let entitlement, let data = try? JSONEncoder().encode(entitlement) {
            Plus.defaults?.set(data, forKey: key)
        } else {
            Plus.defaults?.removeObject(forKey: key)
        }
    }
}

#if DEBUG

    /// Settings → Developer → Busu+: a forced access state and an earlier or
    /// later gift end, so every state can be looked at on a device. Kept in
    /// the App Group, so the widgets and Live Activities follow them too.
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
            get { Plus.defaults?.string(forKey: forcedKey).flatMap(Forced.init(rawValue:)) }
            set { Plus.defaults?.set(newValue?.rawValue, forKey: forcedKey) }
        }

        static var giftEndsAt: Date? {
            get { Plus.defaults?.object(forKey: giftEndsAtKey) as? Date }
            set { Plus.defaults?.set(newValue, forKey: giftEndsAtKey) }
        }
    }

#endif
