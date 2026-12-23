# Busu screens and debug overrides

| feature | iOS / Android entry | how to reach it |
|---|---|---|
| live map | `Views/MapScreen.swift` / `feature/map/MapScreen.kt` | start screen |
| line sheet | `RouteSheet.swift` / `feature/map/sheet/RouteSheet.kt` | tap a bus, or Search → a line |
| station arrivals | `StopArrivalsView.swift` / `feature/map/sheet/StationSheet.kt` | tap a stop |
| schedules | `SchedulesView.swift` / `feature/schedules/SchedulesScreen.kt` | Schedules tab |
| line timetable (wheels) | `TimetableView.swift` / `feature/map/sheet/TimetableView.kt` | the line sheet, pulled up; Android's classic/wheels switch is Developer → Timetable style |
| search, dial pad | `SearchView.swift`, `DialPad.swift` / `feature/search/SearchScreen.kt` | Search tab |
| favourites | `Services/FavoritesManager.swift` / `design/FavoriteStar.kt` | star on a line or stop |
| settings | `SettingsView.swift` / `feature/settings/SettingsScreen.kt` | Settings |
| onboarding | `OnboardingView.swift` / `feature/onboarding/` | Developer → Replay onboarding |
| status states, app gate | `AppGateView.swift` / `feature/status/` | Developer → Force live status / Force app gate; `docs/app-status.md` |
| Friday reminder, What's New | `FridayTrigger`, `WhatsNew/` / `notifications/`, `feature/whatsnew/` | iOS: Developer → Simulate Friday departure; Android: Developer → Show Vinerea Verde pill. Both: Developer → What's New |
| Busu+ (paywall, gift, locked widgets and lock screen) | `Views/Plus/`, `Shared/Plus/`, `Views/Developer/PlusDevView.swift` / `plus/`, `feature/plus/`, `devtools/PlusDebug.kt` | Developer → Busu+ paywall: paywall presets (no gift, during the gift, purchasing, the thank-you screens), force access, move the gift's end; iOS also shows the paywall cadence and resets its history |

States that are hard to reach live are forced from the bottom of Settings (debug builds, both apps): loading, offline, night, empty, hold loading, the state gallery. On iOS that is two sections, `Debug` (backend, Simulate Friday departure, Replay onboarding) and `Developer` (the rest, ending in Reset all). On Android it is one Developer row that opens a Developer page (`src/debug/.../devtools/DeveloperPage.kt`): `Debug` (backend, Replay onboarding, Reset location permission), then the state gallery, What's New, Busu+ paywall, Timetable style, Show Vinerea Verde pill, the overrides, Force add-widget guide (the steps instead of the launcher's pin prompt) and Reset all.
