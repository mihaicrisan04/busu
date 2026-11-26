import { type Infer, v } from "convex/values";
import { CITY } from "../city";
import { PLUS } from "./config";

export const plusKindValidator = v.union(
  v.literal("free"),
  v.literal("monthly"),
  v.literal("yearly"),
  v.literal("lifetime"),
);
export type PlusKind = Infer<typeof plusKindValidator>;

export const environmentValidator = v.union(
  v.literal("SANDBOX"),
  v.literal("PRODUCTION"),
);
export type Environment = Infer<typeof environmentValidator>;

// what we keep of a RevenueCat webhook event: the anonymous RevenueCat ids,
// never subscriber attributes
export const plusEventFields = {
  eventId: v.string(),
  type: v.string(),
  appUserId: v.optional(v.string()),
  aliases: v.array(v.string()),
  productId: v.optional(v.string()),
  entitlementIds: v.array(v.string()),
  store: v.optional(v.string()),
  environment: environmentValidator,
  periodType: v.optional(v.string()),
  price: v.optional(v.number()),
  currency: v.optional(v.string()),
  priceUsd: v.optional(v.number()),
  cancelReason: v.optional(v.string()),
  purchasedAt: v.optional(v.number()),
  expiresAt: v.optional(v.number()),
  gracePeriodEndsAt: v.optional(v.number()),
  transferredFrom: v.optional(v.array(v.string())),
  transferredTo: v.optional(v.array(v.string())),
  eventAt: v.number(),
};
export const plusEventValidator = v.object(plusEventFields);
export type PlusEvent = Infer<typeof plusEventValidator>;

export const customerFields = {
  kind: plusKindValidator,
  productId: v.optional(v.string()),
  expiresAt: v.optional(v.number()),
  willRenew: v.boolean(),
  billingIssue: v.boolean(),
  store: v.optional(v.string()),
  environment: v.optional(environmentValidator),
  // the latest webhook event applied, so a late retry can't roll state back
  lastEventAt: v.optional(v.number()),
};
const customerValidator = v.object(customerFields);
export type Customer = Infer<typeof customerValidator>;

export const FREE: Customer = {
  kind: "free",
  willRenew: false,
  billingIssue: false,
};

const MAX_IDS = 10;

const str = (value: unknown) =>
  typeof value === "string" && value !== "" ? value : undefined;
const num = (value: unknown) =>
  typeof value === "number" && Number.isFinite(value) ? value : undefined;
const strings = (value: unknown) =>
  Array.isArray(value)
    ? [...new Set(value.filter((s): s is string => str(s) !== undefined))]
    : [];

// A RevenueCat webhook body (`{ api_version, event }`) as an event, or null
// when it isn't one.
export function parseEvent(body: unknown): PlusEvent | null {
  const e = (body as { event?: Record<string, unknown> } | null)?.event;
  if (!e || typeof e !== "object") return null;
  const eventId = str(e.id);
  const type = str(e.type);
  const eventAt = num(e.event_timestamp_ms);
  if (!eventId || !type || eventAt === undefined) return null;
  const entitlementIds = strings(e.entitlement_ids);
  const entitlementId = str(e.entitlement_id);
  if (entitlementId && !entitlementIds.includes(entitlementId)) {
    entitlementIds.push(entitlementId);
  }
  const from = strings(e.transferred_from).slice(0, MAX_IDS);
  const to = strings(e.transferred_to).slice(0, MAX_IDS);
  return {
    eventId,
    type,
    appUserId: str(e.app_user_id),
    aliases: strings(e.aliases).slice(0, MAX_IDS),
    productId: str(e.product_id),
    entitlementIds,
    store: str(e.store),
    environment: e.environment === "SANDBOX" ? "SANDBOX" : "PRODUCTION",
    periodType: str(e.period_type),
    price: num(e.price_in_purchased_currency),
    currency: str(e.currency),
    priceUsd: num(e.price),
    cancelReason: str(e.cancel_reason),
    purchasedAt: num(e.purchased_at_ms),
    expiresAt: num(e.expiration_at_ms),
    gracePeriodEndsAt: num(e.grace_period_expiration_at_ms),
    ...(from.length > 0 && { transferredFrom: from }),
    ...(to.length > 0 && { transferredTo: to }),
    eventAt,
  };
}

// An unlisted product still sells something: one that never expires is a
// lifetime, else the period tells monthly from yearly.
export function kindOf(
  productId: string | undefined,
  purchasedAt?: number,
  expiresAt?: number,
): Exclude<PlusKind, "free"> {
  const listed = (PLUS.products as Record<string, PlusKind>)[productId ?? ""];
  if (listed && listed !== "free") return listed;
  if (expiresAt === undefined) return "lifetime";
  const days = (expiresAt - (purchasedAt ?? expiresAt)) / 86_400_000;
  return days > 40 ? "yearly" : "monthly";
}

const grantsPlus = (e: PlusEvent) =>
  e.entitlementIds.includes(PLUS.entitlement) ||
  (e.productId !== undefined && e.productId in PLUS.products);

// RevenueCat reports a refund as a cancellation by customer support
export const isRefund = (e: PlusEvent) =>
  e.type === "CANCELLATION" && e.cancelReason === "CUSTOMER_SUPPORT";

const GRANTS = new Set([
  "INITIAL_PURCHASE",
  "RENEWAL",
  "UNCANCELLATION",
  "NON_RENEWING_PURCHASE",
  "PRODUCT_CHANGE",
  "SUBSCRIPTION_EXTENDED",
  "TEMPORARY_ENTITLEMENT_GRANT",
  "REFUND_REVERSED",
]);

// A customer's state after one of their events, or null when the event
// changes nothing. Transfers move state between ids and are applied by the
// caller (`transfer`).
export function transition(
  current: Customer | null,
  e: PlusEvent,
): Customer | null {
  if (!grantsPlus(e)) return null;
  if (current?.lastEventAt !== undefined && e.eventAt < current.lastEventAt) {
    return null;
  }
  const now = current ?? FREE;
  const kind = kindOf(e.productId, e.purchasedAt, e.expiresAt);
  const stamped = { store: e.store, environment: e.environment };
  // a lifetime holder's subscription events don't touch their lifetime
  if (now.kind === "lifetime" && kind !== "lifetime") {
    return { ...now, lastEventAt: e.eventAt };
  }

  let next: Customer;
  if (GRANTS.has(e.type)) {
    next = {
      kind,
      productId: e.productId,
      expiresAt: kind === "lifetime" ? undefined : e.expiresAt,
      willRenew: kind !== "lifetime",
      billingIssue: false,
      ...stamped,
    };
  } else if (isRefund(e) || e.type === "EXPIRATION") {
    next = {
      ...FREE,
      productId: e.productId,
      expiresAt: e.expiresAt,
      ...stamped,
    };
  } else if (e.type === "CANCELLATION" || e.type === "SUBSCRIPTION_PAUSED") {
    next = {
      ...now,
      ...(now.kind === "free" && { kind, productId: e.productId }),
      expiresAt: e.expiresAt ?? now.expiresAt,
      willRenew: false,
    };
  } else if (e.type === "BILLING_ISSUE") {
    // access holds through the store's grace period
    next = {
      ...now,
      ...(now.kind === "free" && { kind, productId: e.productId }),
      expiresAt: e.gracePeriodEndsAt ?? e.expiresAt ?? now.expiresAt,
      billingIssue: true,
    };
  } else {
    return null;
  }
  return { ...next, lastEventAt: e.eventAt };
}

export type PlusAccess =
  | { kind: "lifetime" | "monthly" | "yearly"; entitled: true; until?: number }
  | { kind: "gift"; entitled: true; until: number }
  | { kind: "free"; entitled: false };

// Paid state first, then the launch gift, else free.
export function accessFrom(customer: Customer | null, now: number): PlusAccess {
  if (customer?.kind === "lifetime") {
    return { kind: "lifetime", entitled: true };
  }
  if (
    (customer?.kind === "monthly" || customer?.kind === "yearly") &&
    (customer.expiresAt === undefined || customer.expiresAt > now)
  ) {
    return { kind: customer.kind, entitled: true, until: customer.expiresAt };
  }
  if (now < PLUS.giftEndsAt) {
    return { kind: "gift", entitled: true, until: PLUS.giftEndsAt };
  }
  return { kind: "free", entitled: false };
}

type RestEntitlement = {
  product_identifier?: string;
  purchase_date?: string | null;
  expires_date?: string | null;
  grace_period_expires_date?: string | null;
};
type RestPurchase = {
  store?: string;
  // a string on Play, a number on the App Store
  store_transaction_id?: string | number | null;
  expires_date?: string | null;
  auto_resume_date?: string | null;
  refunded_at?: string | null;
  is_sandbox?: boolean;
  unsubscribe_detected_at?: string | null;
  billing_issues_detected_at?: string | null;
};
export type RestSubscriber = {
  subscriber?: {
    entitlements?: Record<string, RestEntitlement>;
    subscriptions?: Record<string, RestPurchase>;
    non_subscriptions?: Record<string, RestPurchase[]>;
  };
};

export const time = (date: string | null | undefined) =>
  date ? Date.parse(date) : undefined;

// `GET /v1/subscribers/{id}` as a customer.
export function fromSubscriber(body: RestSubscriber): Customer {
  const s = body.subscriber;
  const entitlement = s?.entitlements?.[PLUS.entitlement];
  const productId = entitlement?.product_identifier;
  if (!entitlement || !productId) return FREE;
  const expiresAt =
    time(entitlement.grace_period_expires_date) ??
    time(entitlement.expires_date);
  const kind = kindOf(productId, time(entitlement.purchase_date), expiresAt);
  const purchase =
    s?.subscriptions?.[productId] ??
    s?.non_subscriptions?.[productId]?.slice(-1)[0];
  return {
    kind,
    productId,
    expiresAt: kind === "lifetime" ? undefined : expiresAt,
    willRenew:
      kind !== "lifetime" &&
      !purchase?.unsubscribe_detected_at &&
      !purchase?.billing_issues_detected_at,
    billingIssue: Boolean(purchase?.billing_issues_detected_at),
    store: purchase?.store,
    environment: purchase?.is_sandbox ? "SANDBOX" : "PRODUCTION",
  };
}

export const METRICS = [
  "purchases",
  "renewals",
  "cancellations",
  "refunds",
  "billingIssues",
  "expirations",
  "productChanges",
  "transfers",
] as const;
export type Metric = (typeof METRICS)[number];

// The daily counter an event bumps, if any.
export function metricOf(e: PlusEvent): Metric | null {
  switch (e.type) {
    case "INITIAL_PURCHASE":
    case "NON_RENEWING_PURCHASE":
      return "purchases";
    case "RENEWAL":
      return "renewals";
    case "CANCELLATION":
      return isRefund(e) ? "refunds" : "cancellations";
    case "BILLING_ISSUE":
      return "billingIssues";
    case "EXPIRATION":
      return "expirations";
    case "PRODUCT_CHANGE":
      return "productChanges";
    case "TRANSFER":
      return "transfers";
    default:
      return null;
  }
}

const cityDate = new Intl.DateTimeFormat("en-CA", { timeZone: CITY.timeZone });
// the calendar day in Cluj, YYYY-MM-DD
export const dayOf = (at: number) => cityDate.format(at);
