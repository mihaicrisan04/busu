# iOS UI bugs — fix after v1

> **Status:** backlog · **Updated:** 2026-10-28

Found by the 2026-10-22 App Store capture pass (`assets/app-store/raw/INDEX.md`, files marked **Reference**). Mihai's call: v1 ships as-is, fix in the first update.

- ~~**Timetable minutes wrap or overlap**~~ — fixed on `mihai/release-1.1-fixes` (1.1.0). Still reproduced on main 2026-10-28: `FlowLayout` measured rows against the proposed width but broke them against the (pixel-rounded) placed bounds, so a full row's last minute landed on a row the height never counted; the direction flip crossfaded the two header titles over each other. iOS minutes now sit in fixed cells (pill included), and the flipped title fades in alone. Android: `FlowRow` measures and places in one pass, so no wrap/overlap there (`raw/ro/light/15`, `23`; `raw/en/light/14`, `22`).
- ~~**Connection chip wraps into the next stop**~~ — fixed on `mihai/release-1.1-fixes`: same `FlowLayout` root cause. Android doesn't reproduce (`FlowRow`) (`raw/ro/light/26`).
- ~~**Untranslated RO labels**~~ — fixed on `mihai/release-1.1-fixes`. Still reproduced on main 2026-10-28: "Line page", "Buy a ticket" and its subtitle were never extracted into `Localizable.xcstrings`, so they fell back to English. Android already had all of Settings in `values-ro` (`raw/ro/light/07`).
- ~~**"Next bus" button covers the 24pay tile**~~ — fixed on `mihai/release-1.1-fixes`: the iOS toolbar hides at the peek detent. Android doesn't reproduce: its 300dp peek fits both tiles with the action bar below them, though the bar now sits over the favourite star #80 moved onto the timetable title (`raw/ro/light/14`).
- **Dark selected vehicle badge contrast** — already noted in `docs/design.md`.

From the 2026-10-23 reviewer-simulation QA (`/tmp/busu-qa/report.md`, not kept):

- **Accessibility text sizes break the line page** — at the largest Dynamic Type size the destination, ticket text, timetable hour digits and toolbar truncate or overlap. No crash. Needed before claiming the Larger Text accessibility label.
- **Website on launch day** — the landing footer still says "App Store coming soon" (swap for the App Store badge + link once approved), and the privacy policy mentions Android. Website only, not app metadata, so not a review risk.
- **Language switch on the website** jumps to the homepage instead of the same page in the other language.
