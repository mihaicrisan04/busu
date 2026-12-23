# Busu release notes

```yaml
version: x.y.0
released: null            # set in step 8, when it reaches users
platforms: [ios, android]
notes:
  ro:
    - …
  en:
    - …
play: { ro: "…", en: "…" }        # only when the notes are over 500 characters
testers: { ro: "…", en: "…" }     # what TestFlight testers should try
highlights:                       # the in-app What's New sheet (BUSU-25, BUSU-137); x.y.0 only, the schema rejects them on patches
  items:                          # 1–4, the changes worth stopping someone for; ids below live in apps/landing/src/release-notes.ts
    - icon: widget                # one of WHATS_NEW_ICONS: the picture when there is no graphic
      graphic: homeScreen         # one of WHATS_NEW_GRAPHICS, the item's picture in both apps
      tab: { ro: "…", en: "…" }   # the pill tab, at most WHATS_NEW_TAB_MAX characters
      chip: gift                  # optional: one of WHATS_NEW_CHIPS
      title: { ro: "…", en: "…" }
      body: { ro: "…", en: "…" }
      action: addWidget           # optional secondary button: one of WHATS_NEW_ACTIONS
      afterGift:                  # optional: title, body and action once the Busu+ gift is over, for non-buyers
        title: { ro: "…", en: "…" }
        body: { ro: "…", en: "…" }
      android:                    # optional: only the fields where Android's wording differs (title, body, tab, afterGift)
        afterGift: { title: { ro: "…", en: "…" }, body: { ro: "…", en: "…" } }
```

- **What goes in:** user-visible changes only, 4–9 bullets per language, most noticeable first. Backend, CI and refactors stay out.
- **Voice:** `docs/copy.md`. RO can carry a bullet EN doesn't need (e.g. "Setările sunt acum complet în română").
- **Quote** any bullet that contains `": "`, or YAML reads it as a map, and every `{ ro: …, en: … }` string with a comma, or YAML cuts it there (the schema rejects the stray key).
- **Highlights** are not the notes again: a few short, concrete wins, a title and one line each. After writing them, `mise run release:whats-new` bundles them into both apps (`whats-new.json`, committed with the notes); `mise run check` fails while it's stale.
Check with `mise run release:notes x.y.z appstore ro` (and `en`, `play`, `testflight`).

Lead with what riders notice in the first minute. Give removals and changed defaults their own bullets. End with one or two fixes described by symptom and trigger. Verify names and platforms against each PR. Maximum 200 characters per bullet, no em dashes.
