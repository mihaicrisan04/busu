---
name: busu-email
description: Emails to Busu users (launch news, waitlist, future newsletters) built in the composer and sent as Resend broadcasts. Use when writing, previewing, scheduling or sending one, or when touching Resend contacts, segments or topics.
---

# Busu email

Building an email: `apps/composer/AGENTS.md` → Emails.

- **Upload:** `mise run email:broadcast` creates a Resend draft for one segment and locale. It never sends.
- **Send:** only on Mihai's go, with the `resend` CLI (profile `busu-cluj`). Before scheduling, run `date`: "tomorrow at 7" said after midnight means today. Read the status back after.
- **Audience:** contacts and segments are made by hand (BUSU-125 automates it). The free plan allows 3 segments and keeps at least one.
- **Consent:** the privacy policy says waitlist emails are for launch news only. Anything else needs the policy updated first.
