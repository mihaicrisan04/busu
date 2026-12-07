import CoreLocation
import Foundation

/// Cluj's facts in one place (BUSU-17): a second city replaces this, not the
/// screens that read it.
enum City {
    static let timeZone = TimeZone(identifier: "Europe/Bucharest")!
    /// One CTP trip, in lei.
    static let ticketPrice: Decimal = 3.5
    /// Where the map opens before it knows where you are.
    static let center = CLLocationCoordinate2D(latitude: 46.7712, longitude: 23.6236)
    /// A rough box around the city: launch only centres on you inside it.
    static let bounds = (latitude: 46.70 ... 46.84, longitude: 23.52 ... 23.75)
    /// CTP's SMS ticketing: text the line number here.
    static let smsTicketNumber = "7479"
    /// The ticketing app, 24pay: its URL scheme, and its App Store page when
    /// it isn't installed.
    static let ticketAppURL = URL(string: "payby24pay://")!
    static let ticketAppStoreURL = URL(string: "https://apps.apple.com/ro/app/24pay/id1282006921")!
    /// The notice CTP Cluj's open-data terms require, word for word
    /// (docs/compliance/tranzy).
    static let attribution =
        "Copyright © Romania, 2023, Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA. All rights reserved."
    /// When buses run, in minutes on the service day's clock (`ServiceClock`):
    /// 04:30 to 00:30 the night after, as `serviceHours` in convex/city.ts.
    static let serviceHours = (4 * 60 + 30) ..< (24 * 60 + 30)
}
