# Compliance records

Evidence and paperwork for store review, kept in-repo so any submission can
point at it. `permissions.json` is the snapshot `scripts/check-permissions.ts`
compares the iOS permissions against.

## `tranzy/` — third-party data authorization (guideline 5.2.2)

App Review can demand proof we're allowed to use Tranzy/CTP data. Drop here,
exported from apps.tranzy.ai while logged in:

- `portal-terms.pdf` — the general Tranzy portal T&C
- `ctp-cluj-agency-terms.pdf` — the CTP Cluj per-agency terms accepted at
  API-key creation
- `account-key-page.png` — screenshot of the account page showing the issued
  key. **Crop or blur the key value itself** — this folder is committed; only
  the fact that a key was issued matters, never the secret.
- note in `notes.md` whether the terms require in-app attribution ("data
  provided by …") — decides the about-screen credit.

## `apple/` — developer account paperwork

- enrollment confirmation (individual account)
- DSA status (screenshot of the compliance page). Busu was a non-trader through 1.2; trader status for Busu+ is still pending (no verification code arrives; Apple Support case 103025483589, BUSU-56)
- Small Business Program confirmation (approved 2026-12-12, screenshot still to add)
- anything App Review sends worth keeping (rejection/resolution threads)

## `google/`: Play Console paperwork

- payments profile (screenshot), for trader status and paid products

## `revenuecat/`: Busu+ processor

- the signed data processing agreement (screenshot)
