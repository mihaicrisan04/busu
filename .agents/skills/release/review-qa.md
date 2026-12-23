# TestFlight review QA

**App Review traps** (iOS, on the TestFlight build; reviewers are far from Cluj, on IPv6-only Wi-Fi, often on an iPad):

- **Fresh install, nothing granted** (2.1): delete the app, install it from TestFlight, deny location and notifications. It opens on the map over Cluj with live vehicles, no crash or hang, and every feature degrades instead of breaking.
- **Offline:** relaunch in airplane mode: the offline banner shows, not an endless spinner.
- **IPv6-only** (2.1): with the Mac on Ethernet or USB, ⌥-click the ⓘ next to System Settings → General → Sharing → Internet Sharing, turn on "Create NAT64 Network" and share over Wi-Fi. On the iPhone, turn on airplane mode, then Wi-Fi alone, and join it: map, vehicles, departures and search all load.
- **iPad** (2.1): install the same TestFlight build on an iPad and go through the map, a line, search and Settings: no crash, nothing clipped.
- **Nothing unfinished or hidden** (2.1, 2.5.19): no "Soon" or dead rows, every Settings link opens a live page, and no feature waits for a remote flag to switch on.
- **Store matches the build** (5.1.1, 2.3): a new or upgraded SDK, permission or data type also updates `apps/ios/Sources/Resources/PrivacyInfo.xcprivacy` (Organizer → Generate Privacy Report on the archive lists the required-reason APIs), its RO/EN purpose string, the App Privacy table and review notes in `docs/app-store/listing.md`, and the privacy policy. Screenshots still show the current UI. No store text mentions beta or Android, and Busu+ prices only appear as the store shows them: no hardcoded amounts, "was" prices or discounts.
- **First in-app purchases** (3.1.1, 1.3 and any release adding a product): each product in App Store Connect has its review screenshot and is attached to this version before submitting (they're reviewed with it), the review notes explain the gift (everything unlocked until 2027-03-08), and DSA trader status is live before Busu+ sells in the EU. Products and notes: `docs/app-store/listing.md`, `docs/play-store/listing.md`.
