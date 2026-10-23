# iOS UI bugs — fix after v1

> **Status:** backlog · **Updated:** 2026-10-23

Found by the 2026-10-22 App Store capture pass (`assets/app-store/raw/INDEX.md`, files marked **Reference**). Mihai's call: v1 ships as-is, fix in the first update.

- **Timetable minutes wrap or overlap** — dense hour rows push the last minute into the next row, glyphs overlap after a direction change and around the highlighted next departure (`raw/ro/light/15`, `23`; `raw/en/light/14`, `22`).
- **Connection chip wraps into the next stop** — a `+14` chip on the stop rail overlaps the following stop label (`raw/ro/light/26`).
- **Untranslated RO labels** — some ticket rows in Settings stay English in the Romanian UI (`raw/ro/light/07`).
- **"Next bus" button covers the 24pay tile** at the lowest route-sheet detent (`raw/ro/light/14`).
- **Dark selected vehicle badge contrast** — already noted in `docs/design.md`.

From the 2026-10-23 reviewer-simulation QA (`/tmp/busu-qa/report.md`, not kept):

- **Accessibility text sizes break the line page** — at the largest Dynamic Type size the destination, ticket text, timetable hour digits and toolbar truncate or overlap. No crash. Needed before claiming the Larger Text accessibility label.
- **Website on launch day** — the landing footer still says "App Store coming soon" (swap for the App Store badge + link once approved), and the privacy policy mentions Android. Website only, not app metadata, so not a review risk.
- **Language switch on the website** jumps to the homepage instead of the same page in the other language.
