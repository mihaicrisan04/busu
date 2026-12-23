---
name: copywriting
description: Write or review Busu user-facing RO and EN copy for apps, landing, stores, releases, email and social.
---

# Copywriting (Busu Cluj)

Read `docs/copy.md` for voice and `references/busu.md` for facts and glossary. Match nearby strings. The voice guide wins. State the diagnosis in one line. Preserve Mihai's language and angle in drafts. For point edits touch only the requested text.

## Surfaces

| Surface | Where | Notes | Check |
|---|---|---|---|
| iOS strings | `apps/ios/Sources/Resources/Localizable.xcstrings`, `InfoPlist.xcstrings` (permission prompts) | EN keys, RO translations; plurals via variations | `mise run check` (check-strings, check-permissions) |
| Android strings | `apps/android/app/src/main/res/values{,-ro}/strings_*.xml` | same wording as iOS unless the platform differs | `mise run check` |
| Landing | `apps/landing/src/i18n.ts` (incl. help, privacy, terms, `/orar`) | `[bus]` `[tram]` tokens become glyphs | `mise run check` |
| Store listings | `docs/app-store/listing.md`, `docs/play-store/listing.md` | subtitle 30, promo 170, keywords 100, Play short 80 | `bun scripts/check-listings.ts` |
| Release notes | `releases/x.y.z.yml` (`notes`, `play`, `testers`, `highlights`) | one change per bullet, what the user sees | `mise run release:notes <v> <appstore\|play\|testflight> <ro\|en>` |
| Status messages | `status.json` via `app-status` skill | short, honest ETA or none | — |
| Social | `apps/composer/src/social/posts/*.ts` | also follow `busu-social-content` | `mise run social:render` |
| Emails | `apps/composer/src/email/emails/*.ts` | maker's voice, plain paragraphs, one CTA link; Resend broadcasts | `mise run email:render` |

Every string ships in RO and EN, on iOS and Android alike (AGENTS.md → Hit every surface). New data collection or permissions also change the privacy policy, help page and listing.

## RO and EN

- **Write both natively.** Draft RO first (the primary market and the App Store's primary language), then write the EN for an English speaker in Cluj. Never translate word for word: if the literal translation reads stiff in either language, rewrite that one.
- **Same facts, same order.** RO may carry a line EN doesn't need (e.g. "Setările sunt acum complet în română"), never a different claim.
- **Romanian register:** "tu", short verbs, everyday words. English loanwords people say ("live", "reminder", "feedback", "tap" in posts) beat stilted Romanian ones. Diacritics always (ă â î ș ț, comma-below ș/ț, never cedilla ş/ţ).
- **Use the glossary** in `references/busu.md`. One word per thing, repeated: a stop is "stație" everywhere, not "stație" here and "oprire" there.

## Drafting

Write as one person in Cluj. Describe the visible outcome in concrete terms. Check each claim against both shipped apps. Name gaps as [NEED] and offer a supported alternative. Keep personality to one or two lines per surface. Skip hype, emoji and exclamation marks except genuine thanks. Run the self-check in `references/ai-tells.md` in both languages.

## UI microcopy

Most Busu copy is UI. For strings inside the apps:

- **Buttons say what happens:** "Cumpără bilet", "Deschide Setările", "Adaugă la favorite". Not "OK", "Trimite", "Continuă" unless that's literally the step.
- **Empty and error states** say what's going on and what to do, in the maker's voice when the app is the one acting: "Nu ajung la server. Verifică-ți conexiunea. Eu mai încerc."
- **Permission prompts** say what the user gets and that it stays on the phone, in one or two sentences. Changes here also touch the privacy policy and App Review notes.
- **Length:** match the neighbouring strings and the space. Romanian runs ~20–30% longer than English: check the RO string fits wherever the EN one barely does.
- **Sentence case** everywhere except the listing's section headers, which are uppercase by convention.

## Landing and store pages

For the landing hero, feature sections and store descriptions, the page frameworks in `references/copy-frameworks.md` apply (the "Now you can" test, discomfort → vision → path, headline formulas). Busu's positioning is in `references/busu.md`; skip the pricing, B2B and testimonial templates, Busu has none of that.

## Output

- **In the repo:** write both languages straight into the files, run the surface's check, and paste its output.
- **High-visibility lines** (landing hero, store subtitle and promo text, a post's hook, a release's first bullet): give two or three options per language with a one-line rationale, recommend one, and write the recommendation into the file.
- **Point edits:** only the changed lines, with a one-line reason each.
