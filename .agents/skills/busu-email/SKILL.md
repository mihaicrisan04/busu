---
name: busu-email
description: Draft, schedule or send Busu emails via Resend and manage contacts, segments or topics.
---

# Busu email

Building an email: `apps/composer/AGENTS.md` → Emails.

- **Upload:** `mise run email:broadcast` creates a Resend draft for one segment and locale. It never sends.
- **Send:** only on a direct request, with the `resend` CLI (profile `busu-cluj`). Before scheduling, run `date`: "tomorrow at 7" said after midnight means today. Read the status back after.
- **Audience:** contacts and segments are made by hand. The free plan allows 3 segments and keeps at least one.
- **Consent:** the privacy policy says waitlist emails are for launch news only. Anything else needs the policy updated first.
