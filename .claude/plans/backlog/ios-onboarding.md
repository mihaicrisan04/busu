# iOS onboarding

> **Status:** needs-shaping · **Updated:** 2026-06-13

## Goal

First-run onboarding (Kavsoft-style, animated) that introduces the app, primes +
requests permissions, and offers optional sign-in.

## Likely shape

- 2–4 animated intro pages — what the app does (live buses, day-split schedules,
  favourites).
- **Location primer** → explain value before the system prompt → request
  when-in-use (see `ios-user-location.md`).
- **Notification primer** (arrival alerts / announcements) → optional.
- **Optional account step** → defer to `clerk-auth.md`; allow skip / anonymous.
- Persist an `onboarded` flag (`@AppStorage` now → `backend-user-preferences.md`
  once accounts exist).

## Open questions

- mandatory sign-in or fully skippable for v1?
- page count + visual style (confirm the exact Kavsoft references the user means).
- re-show after major updates / new tabs (e.g., Announcements launch)?

## Refs

- Kavsoft onboarding tutorials (user reference).
- ties to: `ios-user-location.md`, `clerk-auth.md`, `backend-user-preferences.md`,
  `ios-tab-navigation.md`.
