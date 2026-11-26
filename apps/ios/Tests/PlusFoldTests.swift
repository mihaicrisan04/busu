import CoreGraphics
import Testing
@testable import Busu

struct PlusFoldTests {
    /// The iPhone 17's measurements at the roomy layout.
    private let roomyHero: CGFloat = 479
    private let roomyCard: CGFloat = 373
    private let artHeight: CGFloat = 329

    private func fold(screen: CGFloat) -> PlusFold {
        .fitting(screen: screen, roomyHero: roomyHero, roomyCard: roomyCard, artHeight: artHeight)
    }

    private func cardBottom(_ fold: PlusFold) -> CGFloat {
        roomyHero - fold.heroSaving(artHeight: artHeight) + roomyCard - fold.cardSaving
    }

    @Test func tallPhonesKeepTheRoomyLayout() {
        #expect(fold(screen: 956).squeeze == 0)
        #expect(fold(screen: 956) == PlusFold())
    }

    @Test func shorterPhonesSqueezeJustEnoughForTheCardAndTheNote() {
        for screen: CGFloat in [874, 844, 812] {
            let fold = fold(screen: screen)
            #expect(fold.squeeze > 0 && fold.squeeze < 1)
            #expect(abs(screen - cardBottom(fold) - PlusFold.roomBelowCard) < 0.5)
        }
    }

    @Test func theShorterTheScreenTheTighter() {
        #expect(fold(screen: 844).squeeze > fold(screen: 874).squeeze)
    }

    @Test func theSqueezeStopsAtTheTightestLayout() {
        #expect(fold(screen: 600).squeeze == 1)
        #expect(PlusFold(squeeze: 1).titleGap < 0)
        #expect(PlusFold(squeeze: 1).artScale > 0.85)
    }
}
