import { v } from "convex/values";
import type { Doc } from "../_generated/dataModel";
import {
  internalMutation,
  internalQuery,
  type MutationCtx,
  type QueryCtx,
} from "../_generated/server";
import { type Customer, customerFields } from "./state";

export type CustomerRow = Doc<"plusCustomers">;
type Source = CustomerRow["source"];

export const loadCustomer = (ctx: QueryCtx, appUserId: string) =>
  ctx.db
    .query("plusCustomers")
    .withIndex("by_user", (q) => q.eq("appUserId", appUserId))
    .first();

// Replaces what we know of a customer, fields left out included.
export async function saveCustomer(
  ctx: MutationCtx,
  appUserId: string,
  customer: Customer,
  source: Source,
) {
  const row = { appUserId, ...customer, source, updatedAt: Date.now() };
  const current = await loadCustomer(ctx, appUserId);
  if (current) await ctx.db.replace(current._id, row);
  else await ctx.db.insert("plusCustomers", row);
}

const MAX_IDS = 200;

export const byIds = internalQuery({
  args: { appUserIds: v.array(v.string()) },
  handler: async (ctx, { appUserIds }): Promise<CustomerRow[]> => {
    const rows = await Promise.all(
      [...new Set(appUserIds)]
        .slice(0, MAX_IDS)
        .map((id) => loadCustomer(ctx, id)),
    );
    return rows.filter((row) => row !== null);
  },
});

// Keeps a REST lookup, unless a webhook got there first.
export const cacheLookup = internalMutation({
  args: { appUserId: v.string(), customer: v.object(customerFields) },
  handler: async (ctx, { appUserId, customer }) => {
    const current = await loadCustomer(ctx, appUserId);
    if (current?.source === "webhook") return;
    await saveCustomer(ctx, appUserId, customer, "lookup");
  },
});
