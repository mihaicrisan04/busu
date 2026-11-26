import { internal } from "../_generated/api";
import {
  httpAction,
  internalMutation,
  type MutationCtx,
} from "../_generated/server";
import { isAppUserId } from "./access";
import { loadCustomer, saveCustomer } from "./customers";
import { buysLifetimeOnPlay } from "./playRenewal";
import {
  dayOf,
  FREE,
  METRICS,
  metricOf,
  type PlusEvent,
  parseEvent,
  plusEventValidator,
  transition,
} from "./state";

// Constant time for equal lengths, so the header can't be guessed bytewise.
function sameSecret(given: string, expected: string) {
  const a = new TextEncoder().encode(given);
  const b = new TextEncoder().encode(expected);
  let diff = a.length ^ b.length;
  for (let i = 0; i < b.length; i++) diff |= (a[i] ?? 0) ^ b[i];
  return diff === 0;
}

// RevenueCat sends the Authorization header configured on its webhook
// verbatim; without REVENUECAT_WEBHOOK_AUTH nothing is accepted. A retried
// event is answered 200 and ignored.
export const revenueCat = httpAction(async (ctx, request) => {
  const expected = process.env.REVENUECAT_WEBHOOK_AUTH;
  const given = request.headers.get("Authorization");
  if (!expected || given === null || !sameSecret(given, expected)) {
    return new Response("unauthorized", { status: 401 });
  }
  const event = parseEvent(await request.json().catch(() => null));
  if (!event) return new Response("not a RevenueCat event", { status: 400 });
  await ctx.runMutation(internal.plus.webhook.record, { event });
  return new Response(null, { status: 200 });
});

export const record = internalMutation({
  args: { event: plusEventValidator },
  handler: async (ctx, { event }): Promise<"recorded" | "duplicate"> => {
    const seen = await ctx.db
      .query("plusEvents")
      .withIndex("by_event_id", (q) => q.eq("eventId", event.eventId))
      .first();
    if (seen) return "duplicate";
    await ctx.db.insert("plusEvents", event);
    if (event.type === "TRANSFER") {
      await transfer(ctx, event);
    } else {
      const ids = new Set([event.appUserId, ...event.aliases]);
      for (const id of ids) if (id) await apply(ctx, id, event);
    }
    await count(ctx, event);
    const { appUserId } = event;
    if (appUserId && isAppUserId(appUserId) && buysLifetimeOnPlay(event)) {
      await ctx.scheduler.runAfter(
        0,
        internal.plus.playRenewal.cancelRenewals,
        {
          appUserId,
        },
      );
    }
    return "recorded";
  },
});

async function apply(ctx: MutationCtx, appUserId: string, event: PlusEvent) {
  const next = transition(await loadCustomer(ctx, appUserId), event);
  if (next) await saveCustomer(ctx, appUserId, next, "webhook");
}

// A restore on another install moves the purchase to the new id. The old
// state travels with it; when we never saw it, the new ids are forgotten so
// the next check looks them up.
async function transfer(ctx: MutationCtx, event: PlusEvent) {
  const from = event.transferredFrom ?? [];
  const to = event.transferredTo ?? [];
  let moved = null;
  for (const id of from) {
    const row = await loadCustomer(ctx, id);
    if (row && row.kind !== "free" && !moved) moved = row;
  }
  for (const id of to) {
    if (moved) {
      const { appUserId, source, updatedAt, _id, _creationTime, ...customer } =
        moved;
      await saveCustomer(
        ctx,
        id,
        { ...customer, lastEventAt: event.eventAt },
        "webhook",
      );
    } else {
      const row = await loadCustomer(ctx, id);
      if (row) await ctx.db.delete(row._id);
    }
  }
  for (const id of from) {
    await saveCustomer(
      ctx,
      id,
      { ...FREE, lastEventAt: event.eventAt },
      "webhook",
    );
  }
}

async function count(ctx: MutationCtx, event: PlusEvent) {
  const metric = metricOf(event);
  if (!metric) return;
  const date = dayOf(event.eventAt);
  const row = await ctx.db
    .query("plusDaily")
    .withIndex("by_date_env", (q) =>
      q.eq("date", date).eq("environment", event.environment),
    )
    .first();
  const revenueUsd = (row?.revenueUsd ?? 0) + (event.priceUsd ?? 0);
  if (row) {
    await ctx.db.patch(row._id, { [metric]: row[metric] + 1, revenueUsd });
  } else {
    const zero = Object.fromEntries(METRICS.map((m) => [m, 0])) as Record<
      (typeof METRICS)[number],
      number
    >;
    await ctx.db.insert("plusDaily", {
      date,
      environment: event.environment,
      ...zero,
      [metric]: 1,
      revenueUsd,
    });
  }
}
