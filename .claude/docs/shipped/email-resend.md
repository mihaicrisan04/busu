# Domain email on Resend — mihai@busu-cluj.app

> **Status:** mostly shipped (#74); notifications, waitlist emails and a Resend MCP moved to BUSU-7 · **Archived:** 2026-10-29 (last updated 2026-10-26)

## Goal

Move every public contact from `crisanmihai2004@gmail.com` to `mihai@busu-cluj.app`, hosted on Resend, before the public launch push (`review/launch-marketing.md`, Wave 2 on 2026-10-30). The same account then becomes the email layer for the product: waitlist and launch emails, feedback, and later the Android launch and update mailings, all scriptable from the CLI, API, MCP, and Convex.

## Context (researched 2026-10-26)

- **DNS:** busu-cluj.app is on Vercel DNS (`ns1/ns2.vercel-dns.com`). There are **no MX or TXT records** yet, so nothing conflicts. The `vercel` CLI is logged in as `mihaicrisan` and can add records (`vercel dns add`). A wildcard `*` ALIAS exists. Records on `send.` override it for that name only, which is harmless.
- **Gmail address used in:** `apps/landing/src/i18n.ts`, `apps/ios/Sources/Views/SettingsView.swift` (feedback), `apps/android/app/src/main/res/values/strings_settings.xml`, `docs/app-store/listing.md`, and the plans. Build 361 is live with the Gmail address, so that inbox stays valid indefinitely.
- **Resend features that matter here** ([docs index](https://resend.com/docs/llms.txt)):
  - **Inboxes:** real hosted mailboxes on a verified domain. Threads, folders, labels, drafts, search, forwarding to another address, `from_name` per inbox. Usable from the dashboard, API, CLI (`resend inboxes …`) and MCP. A built-in inbox agent triages new mail, and it only ever creates **drafts**, never sends.
  - **Receiving:** an MX record on the domain. Raw inbound goes to a webhook (`email.received`) for anything that isn't an inbox.
  - **Broadcasts + Contacts / Segments / Topics:** marketing mail with managed unsubscribe. Broadcasts don't count against the transactional quota.
  - **Webhooks:** delivered / bounced / complained / opened / clicked, plus `inbox.thread.created` and similar.
  - **Agent tooling:** hosted MCP `https://mcp.resend.com/mcp` (OAuth or Bearer API key), `resend` CLI (`brew install resend/cli/resend`), skills plugin `resend/resend-skills`, markdown docs.
  - **Convex:** official component `@convex-dev/resend` (0.2.10), with queueing, retries, idempotency and webhook status.
  - **SMTP:** `smtp.resend.com` is available if a mail client ever needs to send as the address.
- **Free plan:**
  - 3,000 emails per month and **100 per day**
  - 3 domains, 3 inboxes, 1 webhook endpoint
  - 1,000 marketing contacts and 30-day log retention
  - Inbox mail counts toward the transactional quota. That's plenty for us.
- **Region:** send from `eu-west-1` (Ireland). **Account data is stored in the US regardless of region**, so the privacy policy needs Resend as a processor.

## Approach

**Resend Inboxes is the mailbox, with no Gmail in the loop.**
- One inbox, `mihai@busu-cluj.app`, used everywhere publicly. This matches the first-person maker voice ("scrie-mi"). Use the second inbox slot only if support volume ever needs separating.
- From name: **"Mihai from Busu Cluj"** (decided by Mihai 2026-10-26).
- Agent workflow: the CLI/MCP lets an agent read new threads, summarize feedback, and draft replies. Mihai approves every send, the same rule as Slack. Enable the inbox agent in draft-only mode later, if volume justifies it.
- Tracking: keep open/click tracking **off** on 1:1 mail. It's personal mail, and the privacy policy stays simple.

**Rejected:**
- *Forward to Gmail + Gmail "send as" through Resend SMTP:* threads split across two places, and agents can't see the Gmail side.
- *Google Workspace (€7/mo):* better client apps, but nothing scriptable and it duplicates what Resend already gives.
- *Sending from a subdomain* (Resend's reputation advice): right for bulk mail, wrong for a personal address. Use `news.busu-cluj.app` later, if Broadcasts ever get big.

## Done (2026-10-26)

- Domain `busu-cluj.app` (id `4a80dbfc-3a1b-447e-8f79-37d1166b1bbd`, eu-west-1) is in Mihai's existing Resend account, next to `rngo.ro`. Sending and receiving are both verified. Vercel DNS now has `resend._domainkey` TXT, `send` MX + TXT, `rsend` CNAME, MX on the root (`receive-euw1.forge.rmta.net`) and `_dmarc` `p=none`.
- Inbox `mihai@busu-cluj.app` (id `f3c8ca73-4b70-40fa-a4f4-634fffad7086`), from name "Mihai from Busu Cluj".
- Round trip: rngo.ro → inbox landed as a thread. A draft sent from the inbox to Gmail was `delivered`.
- Branch `mihai/domain-email` (uncommitted): address swapped in landing / iOS / Android / listing, Resend added to the privacy policy (RO + EN, dated 2026-10-26), Android `$geoip_disable`.
- Found: the privacy policy still says the Android app doesn't use analytics. Fix it before the Play release.

## Steps

1. **Mihai:** create an API key with full access in his **existing** Resend account. It already hosts one other domain, and the free plan allows 3 domains and 3 inboxes in total, so check how many inboxes are already used. Hand the key over through T3 `request_secret`. It never goes in the repo.
2. **Agent:** install the CLI, then `resend domains create busu-cluj.app` with region `eu-west-1`. Add the returned records with `vercel dns add`:
   - DKIM TXT `resend._domainkey`
   - SPF TXT and MX on `send`
   - receiving MX on the root, copying the exact value Resend shows (e.g. `receive-euw1.forge.rmta.net`)
   - DMARC TXT `_dmarc` with `v=DMARC1; p=none;` (tighten to `quarantine` after two clean weeks)
3. **Agent:** verify the domain, enable receiving, then create the inbox `mihai@busu-cluj.app` with from name "Mihai from Busu Cluj".
4. **Round-trip test:** Gmail → mihai@ lands in the inbox. A reply lands in Gmail with SPF/DKIM/DMARC passing (check "Show original"). Also check mail-tester.com.
5. **Check how Mihai gets notified of new mail.** If the dashboard doesn't notify him, add a forward copy to Gmail, or `inbox.thread.created` → the Convex webhook.
6. **Waitlist emails** (BUSU-7 drafts): 5 personal messages from the inbox, one per person, in their locale. **Final text and recipients shown to Mihai before sending.**
7. **PR `mihai/domain-email`:**
   - swap the address in landing `i18n.ts`, `listing.md`, Android strings and iOS `SettingsView.swift`
   - privacy policy RO + EN: add Resend as the processor for email correspondence and waitlist mail, US storage, SCCs
   - Android `$geoip_disable` fix
   - landing deploy after merge, when Mihai asks
   - iOS change ships with the next build
   - update the App Store Connect contact and the Play Console developer email by hand
8. **Agent tooling:** add the Resend MCP to `plugbay.toml` (Bearer key) and install the `resend-skills` plugin.

## Later (separate plans)

- `@convex-dev/resend` in the backend: a **double opt-in** confirmation on waitlist signup, so the list stays GDPR-clean for later mailings, and the Android-launch email to the `/android` waitlist.
- Mirror waitlist rows to Resend Contacts with Topics (`android-launch`, `updates`) so Broadcasts get managed unsubscribe.
- A landing contact form posting to the inbox instead of `mailto:`.

## Risks / open questions

- **New domain reputation:** day-one mail from a fresh domain can land in spam. That's why 5 personal emails come first, and replies help. Warm up before any Broadcast.
- **100/day free cap:** fine for now. Inbound counts too.
- **Consent scope:** the waitlist signed up for "tell me when it launches". The launch email is covered. Ongoing newsletters need the double opt-in or Topics consent first.
- **Notifications:** the docs don't say whether Resend notifies on new inbox mail. Settle it in step 5.
- **If Resend goes away:** the MX moves elsewhere and the address survives, because the domain is ours.
