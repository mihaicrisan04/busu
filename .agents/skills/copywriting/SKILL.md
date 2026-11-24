---
name: copywriting
description: Writing, rewriting or reviewing any Busu Cluj copy, in Romanian and English. App strings (iOS xcstrings, Android strings.xml), notifications and permission prompts, the landing site and its help/privacy pages, App Store and Google Play listings, release notes and What's New, status.json messages, social slides and captions. Use for "write copy for", "improve this copy", "rewrite this", "headline", "CTA", "tagline", "this sounds like AI", "make it sound human", "what should this button say", or before shipping any user-facing string. Drafts are free of AI tells in both languages, and every claim is true today.
---

# Copywriting (Busu Cluj)

Write Busu copy that is clear, true, and sounds like Mihai: one person in Cluj who built the transit app he wanted. Adapted from coreyhaines31/marketingskills `copywriting` and owned by this repo now, so edit it freely.

## Before writing

1. **Read `docs/copy.md`.** It's the canonical voice (maker in singular, "reminder", "Busu e gratuită", no em dashes) and wins over this skill wherever they differ.
2. **Read `references/busu.md`.** Product facts, audience, the proof that exists, claims to avoid, and the RO/EN glossary. Ask Mihai only for what's missing from it and the task.
3. **Find the surface** in the table below and open the existing copy around the spot you're writing. Neighbouring strings set the length, tone and terms.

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

## Diagnose first

| Situation | You were given | Your job |
|---|---|---|
| **A. Blank** | a one-line ask, or a new feature with no copy | Build it from `references/busu.md` and the feature. Latitude on angle, none on facts |
| **B. Mihai's draft** | his wording, rough or not | Keep his angle and vocabulary; fix buried leads, vague lines, AI tells, length |
| **C. Point edit** | "fix this string", "shorten the subtitle" | Change only that, plus the minimum around it to fit. Leave the rest untouched |

State the diagnosis in one line with the evidence before writing. In B and C, his word choices are voice choices: if he wrote "autobuzele dorm", don't upgrade it to "nu circulă vehicule".

## Drafting

- **Decompose and lock.** Split the job into units (title, body, button, each bullet). For each, draft two or three candidates, keep the best, fix its worst flaw, lock it. Then read the whole thing once in each language.
- **Three-question gate**, per line:
  1. Can the reader picture it? "Vezi unde e autobuzul tău" beats "informații în timp real".
  2. Can it be proven true or false? "Actualizat la câteva secunde" is a claim; "cea mai bună aplicație" is decoration.
  3. Could the official Tranzy app or Google Maps say this exact line? Then it fails the swap test.
  Three passes, keep it. Two, sharpen the weak one. One or none, rewrite it from the facts or flag `[NEED: ...]`.
- **Ration the punch.** Most lines are plain and specific. A surface gets one or two lines with personality ("Autobuzele dorm", "Busu e la revizie"), usually the title.
- **Leave-it-alone test.** Before delivering, revert every change you can't give a reason for.

## Principles

- **Clarity over cleverness.** Someone reads this at a stop with a bus coming. If a line needs decoding, it failed.
- **What the user sees and does, not what the code does.** Release notes describe the change on screen ("Fișa liniei se deschide doar cât să vezi linia"), never the fix ("Am refactorizat sheet-ul").
- **Specific over vague.** Line numbers, minutes, "la câteva secunde", the SMS number 7479, "vineri dimineața".
- **True today.** Every claim must hold in the shipped app on both platforms. Unsupported claims don't get written: name the claim, say why, offer the closest true version, and say what would unlock it (a rating count, a usage number from PostHog, Android being live on Play).
- **Calm and declarative.** No hype, no exclamation marks except in a genuine thank-you ("mulțumesc!"), no emoji in app or store copy.

## UI microcopy

Most Busu copy is UI. For strings inside the apps:

- **Buttons say what happens:** "Cumpără bilet", "Deschide Setările", "Adaugă la favorite". Not "OK", "Trimite", "Continuă" unless that's literally the step.
- **Empty and error states** say what's going on and what to do, in the maker's voice when the app is the one acting: "Nu ajung la server. Verifică-ți conexiunea. Eu mai încerc."
- **Permission prompts** say what the user gets and that it stays on the phone, in one or two sentences. Changes here also touch the privacy policy and App Review notes.
- **Length:** match the neighbouring strings and the space. Romanian runs ~20–30% longer than English: check the RO string fits wherever the EN one barely does.
- **Sentence case** everywhere except the listing's section headers, which are uppercase by convention.

## No AI tells (both languages)

Never write:

1. **Contrast reveals.** "It's not X, it's Y" / "Nu e X, e Y", "Nativă, nu un site deghizat", "Live, nu din orar". State Y with its reason.
2. **Negation lists.** "No X, no Y, no Z" / "Fără X, fără Y, fără Z". Busu's real absences (no account, no ads, location stays on the phone) are selling points: state them **once per surface, in one plain sentence**, next to the CTA or in the closing paragraph. Everywhere else say what happens.
3. **Trailing pile-ons.** A full claim, then a comma and more clauses. End the sentence at the claim.
4. **Self-answered questions and colon reveals.** "The result?" / "Rezultatul?", "Partea cea mai bună: …". A question in the reader's voice ("Grăbit?") is fine.
5. **Stock openers.** "In today's fast-paced world", "Whether you're…", "Say goodbye to", "Imagine…", and their Romanian twins: "Fie că ești…", "Spune adio…", "Imaginează-ți…", "Descoperă…", "Bun venit în era…".
6. **Em dashes** anywhere in copy.

Full list with Romanian patterns, caps and the self-check: `references/ai-tells.md`. Run its self-check on every draft, in both languages.

## Landing and store pages

For the landing hero, feature sections and store descriptions, the page frameworks in `references/copy-frameworks.md` apply (the "Now you can" test, discomfort → vision → path, headline formulas). Busu's positioning is in `references/busu.md`; skip the pricing, B2B and testimonial templates, Busu has none of that.

## Output

- **In the repo:** write both languages straight into the files, run the surface's check, and paste its output.
- **Diagnosis** first, in one line.
- **High-visibility lines** (landing hero, store subtitle and promo text, a post's hook, a release's first bullet): give two or three options per language with a one-line rationale, recommend one, and write the recommendation into the file.
- **Point edits (C):** only the changed lines, with a one-line reason each.
- Flag gaps as `[NEED: ...]` instead of inventing numbers, quotes or features.
