@testable import Busu
import Testing

/// Stop names as the route title shows them.
struct RouteTitleStopTests {
    @Test(arguments: [
        ("Florești Cetate Plecare", "Florești Cetate"),
        ("VIVO Sosire", "VIVO"),
        ("M-Complex Baciu Sos", "M\u{2011}Complex Baciu"),
        ("M-Biserica Vâlcele Sos.", "M\u{2011}Biserica Vâlcele"),
        ("DEPOU_Tram", "DEPOU Tram"),
        ("N. Balcescu  S", "N. Balcescu S"),
        ("P-ța M. Viteazul Sud", "P\u{2011}ța M. Viteazul Sud"),
        ("M-Floresti Cetate Pl.", "M\u{2011}Floresti Cetate"),
        ("M-Biserica Mera Pl", "M\u{2011}Biserica Mera"),
        ("VIVO Sosire ", "VIVO"),
    ])
    func cleansTheName(raw: String, shown: String) {
        #expect(raw.routeTitleStop == shown)
    }

    @Test(arguments: ["Disp. Bucium", "Guhring N", "M - Savadisla01", "Sosire Est", "Floresti-Cetate", "Florești-Cetate"])
    func leavesOtherNamesAlone(name: String) {
        #expect(name.routeTitleStop == name)
    }
}
