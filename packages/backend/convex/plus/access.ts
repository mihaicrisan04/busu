import { internal } from "../_generated/api";
import type { ActionCtx } from "../_generated/server";
import { PLUS } from "./config";
import type { CustomerRow } from "./customers";
import {
  accessFrom,
  type Customer,
  fromSubscriber,
  type PlusAccess,
  type RestSubscriber,
} from "./state";

// RevenueCat's anonymous ids ($RCAnonymousID:…) and custom ones alike
const APP_USER_ID = /^[\w$:.@-]{1,128}$/;
export const isAppUserId = (id: string) => APP_USER_ID.test(id);

async function lookup(
  appUserId: string,
  key: string,
): Promise<Customer | null> {
  try {
    const response = await fetch(
      `https://api.revenuecat.com/v1/subscribers/${encodeURIComponent(appUserId)}`,
      {
        headers: { authorization: `Bearer ${key}` },
        signal: AbortSignal.timeout(10_000),
      },
    );
    if (!response.ok) {
      console.warn("RevenueCat lookup failed:", response.status);
      return null;
    }
    return fromSubscriber((await response.json()) as RestSubscriber);
  } catch (error) {
    console.warn("RevenueCat lookup failed:", error);
    return null;
  }
}

const trusted = (row: CustomerRow, now: number) =>
  row.source === "webhook" || now - row.updatedAt < PLUS.lookupTrustMs;

// Busu+ access for each RevenueCat app user id: what webhooks told us, else
// the launch gift while it lasts, else a REST lookup (kept in plusCustomers).
// No id, a bad id, no REVENUECAT_SECRET_KEY or a failed lookup reads as
// having no purchase.
export async function plusAccessMany(
  ctx: ActionCtx,
  appUserIds: readonly (string | undefined)[],
  now: number,
): Promise<Map<string | undefined, PlusAccess>> {
  const ids = [...new Set(appUserIds)].filter(
    (id): id is string => id !== undefined && isAppUserId(id),
  );
  const rows: CustomerRow[] =
    ids.length > 0
      ? await ctx.runQuery(internal.plus.customers.byIds, { appUserIds: ids })
      : [];
  const known = new Map(rows.map((row) => [row.appUserId, row]));
  const key = process.env.REVENUECAT_SECRET_KEY;
  let lookups = 0;

  const access = new Map<string | undefined, PlusAccess>();
  for (const id of appUserIds) {
    if (access.has(id)) continue;
    const row = id === undefined ? undefined : known.get(id);
    if (id === undefined || !isAppUserId(id) || (row && trusted(row, now))) {
      access.set(id, accessFrom(row ?? null, now));
      continue;
    }
    const fallback = accessFrom(row ?? null, now);
    if (fallback.entitled || !key || lookups >= PLUS.lookupsPerRun) {
      access.set(id, fallback);
      continue;
    }
    lookups++;
    const customer = await lookup(id, key);
    if (customer) {
      await ctx.runMutation(internal.plus.customers.cacheLookup, {
        appUserId: id,
        customer,
      });
    }
    access.set(id, customer ? accessFrom(customer, now) : fallback);
  }
  return access;
}

export async function plusAccess(
  ctx: ActionCtx,
  appUserId: string | undefined,
  now: number,
): Promise<PlusAccess> {
  const access = await plusAccessMany(ctx, [appUserId], now);
  return access.get(appUserId) ?? accessFrom(null, now);
}
