@testable import Busu
import ConvexMobile
import Network
import Sentry
import Testing

struct TransportTrailTests {
    private let launch = ContinuousClock.now
    private let wifi = NetworkReading(interface: .wifi, isExpensive: false, isConstrained: false)
    private let cellular = NetworkReading(interface: .cellular, isExpensive: true, isConstrained: false)

    @Test func agesFallIntoFewBuckets() {
        let buckets = [0, 4.9, 5, 14.9, 15, 29.9, 30, 59.9, 60, 3600].map { TransportTrail.ageBucket(.seconds($0)) }
        #expect(buckets == ["<5", "<5", "5-15", "5-15", "15-30", "15-30", "30-60", "30-60", ">60", ">60"])
    }

    @Test func beforeAnyReadingEverythingIsUnknown() {
        let tags = TransportTrail(launchedAt: launch).tags(at: launch + .seconds(31))
        #expect(tags == [
            "ws.state": "unknown",
            "ws.state_age_s": "30-60",
            "ws.ever_connected": "false",
            "net.interface": "unknown",
            "net.changed_recently": "false"
        ])
    }

    @Test func aSocketStuckConnectingSinceLaunchNeverConnected() {
        var trail = TransportTrail(launchedAt: launch)
        trail.socketChanged(to: .connecting, at: launch + .seconds(1))
        let tags = trail.tags(at: launch + .seconds(31))
        #expect(tags["ws.state"] == "connecting")
        #expect(tags["ws.state_age_s"] == "30-60")
        #expect(tags["ws.ever_connected"] == "false")
    }

    @Test func aReconnectKeepsEverConnectedAndRestartsTheAge() {
        var trail = TransportTrail(launchedAt: launch)
        trail.socketChanged(to: .connecting, at: launch)
        trail.socketChanged(to: .connected, at: launch + .seconds(1))
        trail.socketChanged(to: .connecting, at: launch + .seconds(50))
        // a repeated state isn't a change
        trail.socketChanged(to: .connecting, at: launch + .seconds(55))
        let tags = trail.tags(at: launch + .seconds(58))
        #expect(tags["ws.state"] == "connecting")
        #expect(tags["ws.state_age_s"] == "5-15")
        #expect(tags["ws.ever_connected"] == "true")
        #expect(trail.details(at: launch + .seconds(58))["ws_state_age_s"] as? Double == 8)
    }

    @Test func onlyAnInterfaceSwitchCountsAsANetworkChange() {
        var trail = TransportTrail(launchedAt: launch)
        trail.networkChanged(to: wifi, at: launch)
        trail.networkChanged(to: NetworkReading(interface: .wifi, isExpensive: false, isConstrained: true), at: launch + .seconds(5))
        #expect(trail.tags(at: launch + .seconds(6))["net.changed_recently"] == "false")
        #expect(trail.tags(at: launch + .seconds(6))["net.constrained"] == "true")

        trail.networkChanged(to: cellular, at: launch + .seconds(10))
        let tags = trail.tags(at: launch + .seconds(39))
        #expect(tags["net.interface"] == "cellular")
        #expect(tags["net.expensive"] == "true")
        #expect(tags["net.changed_recently"] == "true")
        #expect(trail.details(at: launch + .seconds(39))["net_changed_s_ago"] as? Double == 29)
        #expect(trail.tags(at: launch + .seconds(40))["net.changed_recently"] == "false")
    }

    @Test func interfacesPreferWifiAndReadNoneWhenUnsatisfied() {
        func interface(satisfied: Bool = true, _ types: [NWInterface.InterfaceType]) -> NetworkReading.Interface {
            .of(satisfied: satisfied, uses: types.contains)
        }
        #expect(interface([.wifi, .other]) == .wifi)
        #expect(interface([.cellular]) == .cellular)
        #expect(interface([.wiredEthernet]) == .wired)
        #expect(interface([.other]) == .other)
        #expect(interface([]) == .other)
        #expect(interface(satisfied: false, [.wifi]) == .offline)
        #expect(NetworkReading.Interface.offline.rawValue == "none")
    }
}

struct TransportScopeTests {
    @Test func aTransportReportCarriesTheTagsAndRawSeconds() throws {
        let launch = ContinuousClock.now
        var trail = TransportTrail(launchedAt: launch)
        trail.socketChanged(to: .connecting, at: launch)
        trail.networkChanged(to: NetworkReading(interface: .wifi, isExpensive: false, isConstrained: false), at: launch)
        let scope = Scope()
        trail.annotate(scope, at: launch + .seconds(30.04))

        let event = scope.serialize()
        let tags = try #require(event["tags"] as? [String: String])
        #expect(tags["ws.state"] == "connecting")
        #expect(tags["ws.state_age_s"] == "30-60")
        #expect(tags["ws.ever_connected"] == "false")
        #expect(tags["net.interface"] == "wifi")
        #expect(tags["net.changed_recently"] == "false")
        let context = try #require(event["context"] as? [String: Any])
        let transport = try #require(context["transport"] as? [String: Any])
        #expect(transport["ws_state_age_s"] as? Double == 30)
        #expect(transport["since_launch_s"] as? Double == 30)
    }
}
