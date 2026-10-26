# v2 features — small improvements

> **Status:** backlog · **Updated:** 2026-10-26

Small features and improvements for the updates after v1. Newest at the top. Bugs live in `ios-post-release-ui-bugs.md`. Pro features are in `monetization.md`.

## Language switch in Settings

Today the app follows the system language. The only way to change it is the iOS Settings app, and users don't know about it. Add a "Language / Limbă" row in Settings on both apps.

- **iOS:** the Apple-native route. Keep `Localizable.xcstrings` as it is and add a row that opens `UIApplication.openSettingsURLString`. That page shows the per-app Language picker as soon as the app has more than one localization. A custom in-app picker (`AppleLanguages` + relaunch) is the fallback only if the system page proves too hidden.
- **Android:** per-app language via `locales_config.xml` + `AppCompatDelegate.setApplicationLocales`, so the picker works inline and is also listed in the Android 13+ system settings.
- The website links (help/privacy/terms) already follow the app language, so they come along for free.
- Effort: small. Risk: low.
