import CoreGraphics

/// How tightly the paywall's first screen sits, so shorter phones still show
/// the whole yearly card and a hint of the line under it. Tall phones keep the
/// roomy layout (`squeeze` 0); the shorter the screen, the closer to 1.
struct PlusFold: Equatable {
    var squeeze: CGFloat = 0

    /// Room wanted under the yearly card: a margin and the renewal note's first line.
    static let roomBelowCard: CGFloat = 44

    /// The squeeze that fits the yearly card above the fold.
    /// - Parameters:
    ///   - roomyHero: the hero's height at squeeze 0, less where the cards overlap it.
    ///   - roomyCard: the yearly card's height at squeeze 0.
    ///   - artHeight: the art's height at squeeze 0.
    static func fitting(screen: CGFloat, roomyHero: CGFloat, roomyCard: CGFloat, artHeight: CGFloat) -> PlusFold {
        let overflow = roomyHero + roomyCard + roomBelowCard - screen
        let tightest = PlusFold(squeeze: 1)
        let range = tightest.heroSaving(artHeight: artHeight) + tightest.cardSaving
        return PlusFold(squeeze: min(max(overflow / range, 0), 1))
    }

    // MARK: - Hero

    /// Of the art's width-fitted scale.
    var artScale: CGFloat {
        lerp(1, 0.88)
    }

    /// Negative tucks the title into the empty bottom of the art.
    var titleGap: CGFloat {
        lerp(20, -10)
    }

    var lineGap: CGFloat {
        lerp(6, 2)
    }

    var dotsGap: CGFloat {
        lerp(12, 8)
    }

    var heroBottom: CGFloat {
        lerp(128, 120)
    }

    /// How much shorter the hero is than the roomy one.
    func heroSaving(artHeight: CGFloat) -> CGFloat {
        let roomy = PlusFold()
        return artHeight * (roomy.artScale - artScale) + (roomy.titleGap - titleGap) + (roomy.lineGap - lineGap)
            + (roomy.dotsGap - dotsGap) + (roomy.heroBottom - heroBottom)
    }

    // MARK: - Plan card

    var cardVerticalPadding: CGFloat {
        lerp(20, 14)
    }

    var ticketsGap: CGFloat {
        lerp(10, 6)
    }

    var continueGap: CGFloat {
        lerp(20, 14)
    }

    var perksGap: CGFloat {
        lerp(18, 12)
    }

    /// How much shorter the plan card is than the roomy one.
    var cardSaving: CGFloat {
        let roomy = PlusFold()
        return 2 * (roomy.cardVerticalPadding - cardVerticalPadding) + (roomy.ticketsGap - ticketsGap)
            + (roomy.continueGap - continueGap) + (roomy.perksGap - perksGap)
    }

    private func lerp(_ roomy: CGFloat, _ tight: CGFloat) -> CGFloat {
        roomy + (tight - roomy) * squeeze
    }
}
