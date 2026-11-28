import Foundation
import StoreKit

/// Busu+ outside the app (BUSU-122): once the gift is over, widgets and Live
/// Activities are locked for anyone who hasn't bought it. The widget extension
/// can't ask RevenueCat, so it reads the copy the app saves (`PlusMirror`),
/// and StoreKit's own entitlements when that copy has nothing current.
struct PlusGate {
    var entitlement: PlusEntitlement?
    var giftEndsAt: Date = Plus.giftEndsAt
    #if DEBUG
        var forced: PlusDebugOverride.Forced?
    #endif

    /// What the app last saved.
    static var saved: PlusGate {
        #if DEBUG
            PlusGate(entitlement: PlusMirror.load(), forced: PlusDebugOverride.forced)
        #else
            PlusGate(entitlement: PlusMirror.load())
        #endif
    }

    /// The saved copy, or StoreKit when that copy holds nothing current: a
    /// renewal the app hasn't seen yet, or a mirror that was never written.
    static func current(at now: Date = .now) async -> PlusGate {
        var gate = saved
        if gate.entitlement?.isActive(at: now) != true, let fromStore = await storeEntitlement(at: now) {
            gate.entitlement = fromStore
        }
        return gate
    }

    func access(at date: Date) -> PlusAccess {
        #if DEBUG
            if let forced {
                return forced.access(now: date)
            }
        #endif
        return PlusAccess(entitlement: entitlement, now: date, giftEndsAt: giftEndsAt)
    }

    func isLocked(at date: Date) -> Bool {
        !access(at: date).isEntitled
    }

    /// Locked, and not by a purchase that only looks lapsed: that may be a
    /// renewal on its way. An active one is locked only by a Developer override.
    func isSurelyLocked(at date: Date) -> Bool {
        guard isLocked(at: date) else { return false }
        guard let entitlement else { return true }
        return entitlement.isActive(at: date)
    }

    /// The next moment the lock can flip by itself.
    func nextChange(after date: Date) -> Date? {
        #if DEBUG
            if forced != nil {
                return nil
            }
        #endif
        return PlusAccess.nextChange(entitlement: entitlement, after: date, giftEndsAt: giftEndsAt)
    }

    /// A timeline's entry dates (the first is now): locked now, now alone;
    /// otherwise cut where access next changes, with an entry right then, so
    /// the widget locks on time and WidgetKit reloads from there.
    func entryDates(_ dates: [Date]) -> [Date] {
        guard let now = dates.first else { return [] }
        if isLocked(at: now) {
            return [now]
        }
        guard let change = nextChange(after: now), let last = dates.last, change <= last else { return dates }
        return dates.filter { $0 < change } + [change]
    }

    /// The longest-lasting Busu+ purchase StoreKit vouches for.
    private static func storeEntitlement(at now: Date) async -> PlusEntitlement? {
        var best: PlusEntitlement?
        for await result in Transaction.currentEntitlements {
            guard case let .verified(transaction) = result, transaction.revocationDate == nil,
                  let plan = PlusPlan(productID: transaction.productID)
            else { continue }
            let found = PlusEntitlement(
                plan: plan, expiresAt: transaction.expirationDate, willRenew: false, billingIssue: false
            )
            if found.isActive(at: now), best.map(found.outlasts) ?? true {
                best = found
            }
        }
        return best
    }
}

private extension PlusEntitlement {
    func outlasts(_ other: PlusEntitlement) -> Bool {
        switch (expiresAt, other.expiresAt) {
        case (nil, _): true
        case (_, nil): false
        case let (mine?, theirs?): mine > theirs
        }
    }
}

/// `busu://plus` (`busu-dev://plus` on dev builds): the paywall on one of its
/// pages, from a locked widget or an ended Live Activity.
enum PlusLink {
    static let host = "plus"

    enum Page: String {
        /// The station widget.
        case station
        /// The timetable widgets.
        case widgets
        /// Following a bus on the Lock Screen.
        case lockScreen = "lockscreen"
        /// A watched station's Live Activity.
        case stationWatch = "live"
    }

    /// `trigger` says where the tap came from: `.widget` or `.liveActivity`.
    static func url(page: Page, trigger: PaywallTrigger) -> URL {
        var components = URLComponents()
        components.scheme = StationLink.scheme
        components.host = host
        components.queryItems = [
            URLQueryItem(name: "page", value: page.rawValue),
            URLQueryItem(name: "from", value: trigger.rawValue)
        ]
        return components.url!
    }

    static func page(in url: URL) -> Page? {
        query("page", in: url).flatMap(Page.init(rawValue:))
    }

    static func trigger(in url: URL) -> PaywallTrigger? {
        query("from", in: url).flatMap(PaywallTrigger.init(rawValue:))
    }

    private static func query(_ name: String, in url: URL) -> String? {
        URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first { $0.name == name }?.value
    }
}
