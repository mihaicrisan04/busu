import { v } from "convex/values";
import { internalAction } from "../_generated/server";
import { sendEvent } from "../sentry";
import { PLUS } from "./config";
import { callRevenueCat, subscriberUrl } from "./rest";
import { type PlusEvent, type RestSubscriber, time } from "./state";

// Someone who buys Lifetime on Google Play while a yearly or monthly still
// renews stops paying for it, with no refund (BUSU-59). Apple offers no such
// API, so iOS asks the buyer instead.
export const buysLifetimeOnPlay = (e: PlusEvent) =>
  (e.type === "NON_RENEWING_PURCHASE" || e.type === "INITIAL_PURCHASE") &&
  e.store === "PLAY_STORE" &&
  (PLUS.products as Record<string, string>)[e.productId ?? ""] === "lifetime";

function report(reason: string, appUserId: string, detail?: unknown) {
  console.warn(`Play renewal not cancelled (${reason}):`, String(detail ?? ""));
  return sendEvent({
    level: "warning",
    message: { formatted: `Play renewal not cancelled: ${reason}` },
    fingerprint: ["plus", "cancel-play-renewal", reason],
    tags: { job: "plus" },
    extra: { appUserId, detail: String(detail ?? "") },
  });
}

// The store transactions of Play subscriptions that can still charge: active,
// paused until a resume date, or on hold while Play retries the payment.
export function renewingOnPlay(body: RestSubscriber, now: number): string[] {
  return Object.values(body.subscriber?.subscriptions ?? {}).flatMap((s) => {
    const transaction = s.store_transaction_id;
    const charges =
      (time(s.expires_date) ?? 0) > now ||
      Boolean(s.auto_resume_date) ||
      Boolean(s.billing_issues_detected_at);
    const renews =
      s.store === "play_store" &&
      typeof transaction === "string" &&
      transaction !== "" &&
      !s.unsubscribe_detected_at &&
      !s.refunded_at &&
      charges;
    return renews ? [transaction] : [];
  });
}

// Reads what still renews from RevenueCat and cancels it, so a second run
// finds nothing left to cancel. Never throws: every failure is logged and
// reported.
export const cancelRenewals = internalAction({
  args: { appUserId: v.string() },
  handler: async (_ctx, { appUserId }) => {
    const key = process.env.REVENUECAT_SECRET_KEY;
    if (!key) return report("no REVENUECAT_SECRET_KEY", appUserId);
    try {
      const response = await callRevenueCat(subscriberUrl(appUserId), key);
      if (!response.ok) {
        return report("lookup failed", appUserId, response.status);
      }
      const body = (await response.json()) as RestSubscriber;
      for (const transaction of renewingOnPlay(body, Date.now())) {
        const cancel = await callRevenueCat(
          subscriberUrl(appUserId, "subscriptions", transaction, "cancel"),
          key,
          "POST",
        );
        if (!cancel.ok) {
          await report("cancel refused", appUserId, cancel.status);
        }
      }
    } catch (error) {
      await report("request failed", appUserId, error);
    }
  },
});
