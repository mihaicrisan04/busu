import { v } from "convex/values";
import type { Doc } from "../_generated/dataModel";
import { internalQuery } from "../_generated/server";
import { PLUS } from "./config";
import { loadCustomer } from "./customers";
import { accessFrom, dayOf, type Environment } from "./state";

const PAID = ["monthly", "yearly", "lifetime"] as const;
type Paid = (typeof PAID)[number];
type Actives = Record<Paid, number> & { billingIssue: number };

const empty = (): Actives => ({
  monthly: 0,
  yearly: 0,
  lifetime: 0,
  billingIssue: 0,
});

// For Mihai, through the convex MCP or `convex run plus/stats:overview`:
// who has Busu+ now, by kind and environment, and the daily counts.
export const overview = internalQuery({
  args: { days: v.optional(v.number()) },
  handler: async (ctx, { days = 14 }) => {
    const now = Date.now();
    const actives: Record<Environment, Actives> = {
      PRODUCTION: empty(),
      SANDBOX: empty(),
    };
    for (const kind of PAID) {
      const rows = await ctx.db
        .query("plusCustomers")
        .withIndex("by_kind", (q) => q.eq("kind", kind))
        .collect();
      for (const row of rows) {
        const access = accessFrom(row, now);
        if (access.kind !== kind) continue;
        const env = actives[row.environment ?? "PRODUCTION"];
        env[kind]++;
        if (row.billingIssue) env.billingIssue++;
      }
    }
    const daily: Doc<"plusDaily">[] = await ctx.db
      .query("plusDaily")
      .withIndex("by_date_env", (q) =>
        q.gte("date", dayOf(now - days * 86_400_000)),
      )
      .collect();
    return {
      gift: {
        endsAt: new Date(PLUS.giftEndsAt).toISOString(),
        active: now < PLUS.giftEndsAt,
      },
      actives,
      daily: daily.map(({ _id, _creationTime, ...day }) => day),
    };
  },
});

// One customer's state and latest events, to answer "why did this phone
// lose Busu+".
export const customer = internalQuery({
  args: { appUserId: v.string() },
  handler: async (ctx, { appUserId }) => {
    const row = await loadCustomer(ctx, appUserId);
    const events = await ctx.db
      .query("plusEvents")
      .withIndex("by_user", (q) => q.eq("appUserId", appUserId))
      .order("desc")
      .take(20);
    return {
      customer: row,
      access: accessFrom(row, Date.now()),
      events: events.map((e) => ({
        type: e.type,
        productId: e.productId,
        environment: e.environment,
        at: new Date(e.eventAt).toISOString(),
        expiresAt: e.expiresAt && new Date(e.expiresAt).toISOString(),
      })),
    };
  },
});
