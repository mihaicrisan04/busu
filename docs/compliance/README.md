# Compliance records

Evidence for store review. This repo is public, so git holds only what anyone may read. Screenshots of developer accounts live in iCloud under `assets/compliance/` (see `docs/media.md`), and `.gitignore` keeps images out of this folder.

## In git

- `permissions.json`: the snapshot `scripts/check-permissions.ts` compares the iOS permissions against.
- `tranzy/`: proof that Busu may use Tranzy and CTP data (guideline 5.2.2). `portal-terms.pdf` has the general terms, `ctp-cluj-agency-terms.pdf` the CTP Cluj ones, and `notes.md` what they require, including the attribution.

## In `assets/compliance/`

- `tranzy/`: the account page that lists the issued API keys. Crop or blur a key value if one is ever visible.
- `apple/`: agreements, tax form status and DSA status. Busu was a non-trader through 1.2. Trader status for Busu+ is still pending (BUSU-56). The Small Business Program was approved on 2026-12-12, and its screenshot is still to add. Keep anything App Review sends here too.
- `google/`: the Play payments profile, for trader status and paid products.
- `revenuecat/`: the data processing agreement for Busu+.
