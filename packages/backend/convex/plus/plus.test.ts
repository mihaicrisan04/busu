/// <reference types="vite/client" />
import { convexTest } from "convex-test";
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { internal } from "../_generated/api";
import type { ActionCtx } from "../_generated/server";
import schema from "../schema";
import { plusAccessMany } from "./access";
import { PLUS } from "./config";
import { renewingOnPlay } from "./playRenewal";
import {
  accessFrom,
  type Customer,
  FREE,
  fromSubscriber,
  kindOf,
  metricOf,
  type PlusEvent,
  parseEvent,
  transition,
} from "./state";

const DAY = 86_400_000;
const T0 = Date.UTC(2027, 3, 1, 9);
const AFTER_GIFT = PLUS.giftEndsAt + DAY;
const YEARLY = "com.mihaicrisan.busucluj.yearly";
const MONTHLY = "com.mihaicrisan.busucluj.monthly";
const LIFETIME = "com.mihaicrisan.busucluj.lifetime";

// a RevenueCat webhook body, as its docs show it
function webhookBody(event: Record<string, unknown> = {}) {
  return {
    api_version: "1.0",
    event: {
      id: "CD489E0E-5D52-4D8B-8D8F-2B8B6E4B6A1F",
      type: "INITIAL_PURCHASE",
      app_id: "app1234",
      app_user_id: "$RCAnonymousID:87c6049c58069238dce29853916d624c",
      original_app_user_id: "$RCAnonymousID:87c6049c58069238dce29853916d624c",
      aliases: ["$RCAnonymousID:87c6049c58069238dce29853916d624c"],
      product_id: YEARLY,
      entitlement_ids: ["plus"],
      entitlement_id: null,
      period_type: "NORMAL",
      purchased_at_ms: T0,
      expiration_at_ms: T0 + 365 * DAY,
      event_timestamp_ms: T0,
      environment: "PRODUCTION",
      store: "APP_STORE",
      price: 10.83,
      price_in_purchased_currency: 49.99,
      currency: "RON",
      country_code: "RO",
      subscriber_attributes: { $email: { value: "someone@example.com" } },
      transaction_id: "170000869511114",
      ...event,
    },
  };
}

const event = (fields: Record<string, unknown> = {}) => {
  const parsed = parseEvent(webhookBody(fields));
  if (!parsed) throw new Error("not an event");
  return parsed;
};

// applies events in order, from no state
const replay = (...events: PlusEvent[]) =>
  events.reduce<Customer | null>((c, e) => transition(c, e) ?? c, null);

describe("parseEvent", () => {
  test("keeps the fields we use and nothing personal", () => {
    expect(event()).toEqual({
      eventId: "CD489E0E-5D52-4D8B-8D8F-2B8B6E4B6A1F",
      type: "INITIAL_PURCHASE",
      appUserId: "$RCAnonymousID:87c6049c58069238dce29853916d624c",
      aliases: ["$RCAnonymousID:87c6049c58069238dce29853916d624c"],
      productId: YEARLY,
      entitlementIds: ["plus"],
      store: "APP_STORE",
      environment: "PRODUCTION",
      periodType: "NORMAL",
      price: 49.99,
      currency: "RON",
      priceUsd: 10.83,
      purchasedAt: T0,
      expiresAt: T0 + 365 * DAY,
      eventAt: T0,
    });
  });

  test("refuses what isn't an event", () => {
    expect(parseEvent(null)).toBeNull();
    expect(parseEvent({ event: { type: "RENEWAL" } })).toBeNull();
    expect(parseEvent("hi")).toBeNull();
  });

  test("reads transfers, sandbox and the legacy entitlement_id", () => {
    const e = event({
      type: "TRANSFER",
      app_user_id: undefined,
      entitlement_ids: null,
      entitlement_id: "plus",
      environment: "SANDBOX",
      transferred_from: ["a"],
      transferred_to: ["b", "b"],
    });
    expect(e).toMatchObject({
      environment: "SANDBOX",
      entitlementIds: ["plus"],
      transferredFrom: ["a"],
      transferredTo: ["b"],
    });
    expect(e.appUserId).toBeUndefined();
  });
});

test("kindOf: listed products, then by period", () => {
  expect(kindOf(YEARLY)).toBe("yearly");
  expect(kindOf("plus:monthly")).toBe("monthly");
  expect(kindOf("lifetime")).toBe("lifetime");
  expect(kindOf("other")).toBe("lifetime");
  expect(kindOf("other", T0, T0 + 30 * DAY)).toBe("monthly");
  expect(kindOf("other", T0, T0 + 365 * DAY)).toBe("yearly");
});

describe("transition", () => {
  const purchase = event();
  const expiry = T0 + 365 * DAY;

  test("purchase, renewal", () => {
    expect(replay(purchase)).toEqual({
      kind: "yearly",
      productId: YEARLY,
      expiresAt: expiry,
      willRenew: true,
      billingIssue: false,
      store: "APP_STORE",
      environment: "PRODUCTION",
      lastEventAt: T0,
    });
    const renewal = event({
      id: "r1",
      type: "RENEWAL",
      expiration_at_ms: expiry + 365 * DAY,
      event_timestamp_ms: expiry,
    });
    expect(replay(purchase, renewal)).toMatchObject({
      kind: "yearly",
      expiresAt: expiry + 365 * DAY,
      willRenew: true,
    });
  });

  test("a cancellation keeps access until it expires, uncancelling renews again", () => {
    const cancelled = replay(
      purchase,
      event({
        id: "c1",
        type: "CANCELLATION",
        cancel_reason: "UNSUBSCRIBE",
        event_timestamp_ms: T0 + DAY,
      }),
    );
    expect(cancelled).toMatchObject({
      kind: "yearly",
      expiresAt: expiry,
      willRenew: false,
    });
    const back = transition(
      cancelled,
      event({
        id: "u1",
        type: "UNCANCELLATION",
        event_timestamp_ms: T0 + 2 * DAY,
      }),
    );
    expect(back).toMatchObject({ kind: "yearly", willRenew: true });
  });

  test("expiration and refund end access", () => {
    expect(
      replay(
        purchase,
        event({ id: "e1", type: "EXPIRATION", event_timestamp_ms: expiry }),
      ),
    ).toMatchObject({ kind: "free", willRenew: false });
    expect(
      replay(
        purchase,
        event({
          id: "rf",
          type: "CANCELLATION",
          cancel_reason: "CUSTOMER_SUPPORT",
          expiration_at_ms: T0 + 3 * DAY,
          event_timestamp_ms: T0 + 3 * DAY,
        }),
      ),
    ).toMatchObject({ kind: "free", expiresAt: T0 + 3 * DAY });
  });

  test("a billing issue holds access through the grace period", () => {
    const issue = replay(
      purchase,
      event({
        id: "b1",
        type: "BILLING_ISSUE",
        expiration_at_ms: expiry,
        grace_period_expiration_at_ms: expiry + 16 * DAY,
        event_timestamp_ms: expiry,
      }),
    );
    expect(issue).toMatchObject({
      kind: "yearly",
      billingIssue: true,
      expiresAt: expiry + 16 * DAY,
    });
    expect(accessFrom(issue, expiry + 10 * DAY)).toMatchObject({
      kind: "yearly",
      entitled: true,
    });
    // fixed on the next renewal
    expect(
      transition(
        issue,
        event({
          id: "r2",
          type: "RENEWAL",
          expiration_at_ms: expiry + 365 * DAY,
          event_timestamp_ms: expiry + 2 * DAY,
        }),
      ),
    ).toMatchObject({ billingIssue: false, willRenew: true });
  });

  test("a product change keeps the current plan until the renewal brings the new one", () => {
    const monthly = event({
      product_id: MONTHLY,
      expiration_at_ms: T0 + 30 * DAY,
    });
    const change = event({
      id: "p1",
      type: "PRODUCT_CHANGE",
      product_id: MONTHLY,
      new_product_id: YEARLY,
      expiration_at_ms: T0 + 30 * DAY,
      event_timestamp_ms: T0 + 5 * DAY,
    });
    expect(replay(monthly, change)).toMatchObject({ kind: "monthly" });
    const renewal = event({
      id: "r3",
      type: "RENEWAL",
      product_id: YEARLY,
      expiration_at_ms: T0 + 395 * DAY,
      event_timestamp_ms: T0 + 30 * DAY,
    });
    expect(replay(monthly, change, renewal)).toMatchObject({
      kind: "yearly",
      expiresAt: T0 + 395 * DAY,
    });
  });

  test("lifetime outlasts a subscription's end, not its own refund", () => {
    const lifetime = event({
      id: "l1",
      type: "NON_RENEWING_PURCHASE",
      product_id: LIFETIME,
      expiration_at_ms: null,
      event_timestamp_ms: T0 + DAY,
    });
    const both = replay(purchase, lifetime);
    expect(both).toMatchObject({ kind: "lifetime", willRenew: false });
    expect(both?.expiresAt).toBeUndefined();
    expect(
      transition(
        both,
        event({ id: "e2", type: "EXPIRATION", event_timestamp_ms: expiry }),
      ),
    ).toMatchObject({ kind: "lifetime" });
    expect(
      transition(
        both,
        event({
          id: "rf2",
          type: "CANCELLATION",
          cancel_reason: "CUSTOMER_SUPPORT",
          product_id: LIFETIME,
          expiration_at_ms: T0 + 2 * DAY,
          event_timestamp_ms: T0 + 2 * DAY,
        }),
      ),
    ).toMatchObject({ kind: "free" });
  });

  test("ignores late retries, other entitlements and events without state", () => {
    const later = replay(
      purchase,
      event({ id: "e3", type: "EXPIRATION", event_timestamp_ms: expiry }),
    );
    expect(
      transition(
        later,
        event({ id: "r4", type: "RENEWAL", event_timestamp_ms: T0 + DAY }),
      ),
    ).toBeNull();
    expect(
      transition(null, event({ product_id: "tip", entitlement_ids: ["tips"] })),
    ).toBeNull();
    expect(transition(null, event({ type: "TEST" }))).toBeNull();
  });
});

describe("accessFrom", () => {
  const yearly: Customer = {
    kind: "yearly",
    expiresAt: AFTER_GIFT + DAY,
    willRenew: true,
    billingIssue: false,
  };

  test("everyone has the gift until it ends, then free", () => {
    expect(accessFrom(null, PLUS.giftEndsAt - 1)).toEqual({
      kind: "gift",
      entitled: true,
      until: PLUS.giftEndsAt,
    });
    expect(accessFrom(FREE, PLUS.giftEndsAt)).toEqual({
      kind: "free",
      entitled: false,
    });
  });

  test("the gift lasts through 8 March in Cluj and ends at 9 March 00:00", () => {
    expect(PLUS.giftEndsAt).toBe(Date.parse("2027-03-08T22:00:00Z"));
    expect(accessFrom(null, Date.parse("2027-03-08T23:59:59+02:00")).kind).toBe(
      "gift",
    );
    expect(accessFrom(null, Date.parse("2027-03-09T00:00:00+02:00")).kind).toBe(
      "free",
    );
  });

  test("a purchase shows through the gift and lasts until it expires", () => {
    expect(accessFrom(yearly, T0 - 100 * DAY)).toMatchObject({
      kind: "yearly",
    });
    expect(accessFrom(yearly, AFTER_GIFT)).toMatchObject({
      kind: "yearly",
      entitled: true,
    });
    expect(accessFrom(yearly, AFTER_GIFT + 2 * DAY)).toMatchObject({
      kind: "free",
    });
    expect(
      accessFrom({ ...FREE, kind: "lifetime" }, AFTER_GIFT * 2),
    ).toMatchObject({ kind: "lifetime", entitled: true });
  });
});

describe("fromSubscriber", () => {
  test("an active yearly with a billing issue", () => {
    expect(
      fromSubscriber({
        subscriber: {
          entitlements: {
            plus: {
              product_identifier: YEARLY,
              purchase_date: "2027-04-01T09:00:00Z",
              expires_date: "2028-04-01T09:00:00Z",
              grace_period_expires_date: "2028-04-17T09:00:00Z",
            },
          },
          subscriptions: {
            [YEARLY]: {
              store: "app_store",
              is_sandbox: true,
              unsubscribe_detected_at: null,
              billing_issues_detected_at: "2028-04-01T09:00:00Z",
            },
          },
        },
      }),
    ).toEqual({
      kind: "yearly",
      productId: YEARLY,
      expiresAt: Date.parse("2028-04-17T09:00:00Z"),
      willRenew: false,
      billingIssue: true,
      store: "app_store",
      environment: "SANDBOX",
    });
  });

  test("lifetime, and nobody", () => {
    expect(
      fromSubscriber({
        subscriber: {
          entitlements: {
            plus: { product_identifier: "lifetime", expires_date: null },
          },
          non_subscriptions: { lifetime: [{ store: "play_store" }] },
        },
      }),
    ).toMatchObject({
      kind: "lifetime",
      store: "play_store",
      willRenew: false,
    });
    expect(fromSubscriber({ subscriber: { entitlements: {} } })).toEqual(FREE);
    expect(fromSubscriber({})).toEqual(FREE);
  });
});

test("metricOf counts refunds apart from cancellations", () => {
  expect(metricOf(event())).toBe("purchases");
  expect(
    metricOf(event({ type: "CANCELLATION", cancel_reason: "UNSUBSCRIBE" })),
  ).toBe("cancellations");
  expect(
    metricOf(
      event({ type: "CANCELLATION", cancel_reason: "CUSTOMER_SUPPORT" }),
    ),
  ).toBe("refunds");
  expect(metricOf(event({ type: "TEST" }))).toBeNull();
});

const modules = import.meta.glob("/convex/**/*.ts");
const newTest = () => convexTest(schema, modules);
type TestConvex = ReturnType<typeof newTest>;

const AUTH = "Bearer webhook-secret";
const USER = "$RCAnonymousID:87c6049c58069238dce29853916d624c";

beforeEach(() => {
  vi.useFakeTimers({ toFake: ["Date"] });
  vi.setSystemTime(T0);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
});

const send = (
  t: TestConvex,
  event: Record<string, unknown> = {},
  authorization: string | null = AUTH,
) =>
  t.fetch("/revenuecat/webhook", {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(authorization !== null && { authorization }),
    },
    body: JSON.stringify(webhookBody(event)),
  });

const customers = (t: TestConvex) =>
  t.run((ctx) => ctx.db.query("plusCustomers").collect());
const events = (t: TestConvex) =>
  t.run((ctx) => ctx.db.query("plusEvents").collect());

describe("webhook", () => {
  test("refuses requests without the configured Authorization header", async () => {
    const t = newTest();
    expect((await send(t)).status).toBe(401);
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    expect((await send(t, {}, null)).status).toBe(401);
    expect((await send(t, {}, "Bearer webhook-secreT")).status).toBe(401);
    expect(await events(t)).toEqual([]);
  });

  test("refuses a body that isn't an event", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    const response = await t.fetch("/revenuecat/webhook", {
      method: "POST",
      headers: { authorization: AUTH },
      body: "{not json",
    });
    expect(response.status).toBe(400);
  });

  test("records an event once, however often RevenueCat retries it", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    expect((await send(t)).status).toBe(200);
    expect((await send(t)).status).toBe(200);
    expect(await events(t)).toHaveLength(1);
    expect(await customers(t)).toMatchObject([
      { appUserId: USER, kind: "yearly", source: "webhook", willRenew: true },
    ]);
    const stats = await t.query(internal.plus.stats.overview, {});
    expect(stats.actives.PRODUCTION).toEqual({
      monthly: 0,
      yearly: 1,
      lifetime: 0,
      billingIssue: 0,
    });
    expect(stats.daily).toMatchObject([
      {
        date: "2027-04-01",
        environment: "PRODUCTION",
        purchases: 1,
        revenueUsd: 10.83,
      },
    ]);
  });

  test("a subscription's life, counted per day and environment", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    await send(t, { environment: "SANDBOX" });
    await send(t, {
      id: "b",
      type: "BILLING_ISSUE",
      environment: "SANDBOX",
      grace_period_expiration_at_ms: T0 + 380 * DAY,
      event_timestamp_ms: T0 + DAY,
    });
    await send(t, {
      id: "c",
      type: "CANCELLATION",
      cancel_reason: "BILLING_ERROR",
      environment: "SANDBOX",
      event_timestamp_ms: T0 + DAY + 1,
    });
    await send(t, {
      id: "r",
      type: "CANCELLATION",
      cancel_reason: "CUSTOMER_SUPPORT",
      environment: "SANDBOX",
      price: -10.83,
      expiration_at_ms: T0 + 2 * DAY,
      event_timestamp_ms: T0 + 2 * DAY,
    });
    await send(t, { id: "x", type: "TEST", event_timestamp_ms: T0 + 2 * DAY });

    expect(await customers(t)).toMatchObject([
      { kind: "free", environment: "SANDBOX", lastEventAt: T0 + 2 * DAY },
    ]);
    const { daily, actives } = await t.query(internal.plus.stats.overview, {});
    expect(actives.SANDBOX.yearly).toBe(0);
    expect(daily).toEqual([
      expect.objectContaining({ date: "2027-04-01", purchases: 1 }),
      expect.objectContaining({
        date: "2027-04-02",
        billingIssues: 1,
        cancellations: 1,
      }),
      expect.objectContaining({
        date: "2027-04-03",
        refunds: 1,
        revenueUsd: -10.83,
      }),
    ]);
    expect(daily.every((d) => d.environment === "SANDBOX")).toBe(true);
  });

  test("applies an event to every alias", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    await send(t, { aliases: [USER, "$RCAnonymousID:older"] });
    expect((await customers(t)).map((c) => c.appUserId).sort()).toEqual([
      USER,
      "$RCAnonymousID:older",
    ]);
  });

  test("a transfer moves Busu+ to the restoring install", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    await send(t);
    await send(t, {
      id: "t",
      type: "TRANSFER",
      app_user_id: undefined,
      aliases: [],
      product_id: undefined,
      entitlement_ids: [],
      transferred_from: [USER],
      transferred_to: ["$RCAnonymousID:new"],
      event_timestamp_ms: T0 + DAY,
    });
    const rows = await customers(t);
    expect(rows.find((c) => c.appUserId === USER)).toMatchObject({
      kind: "free",
    });
    expect(
      rows.find((c) => c.appUserId === "$RCAnonymousID:new"),
    ).toMatchObject({
      kind: "yearly",
      expiresAt: T0 + 365 * DAY,
    });
  });

  test("a transfer from someone we never saw forgets the receiving ids", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    await send(t, { app_user_id: "$RCAnonymousID:new", aliases: [] });
    await send(t, {
      id: "t",
      type: "TRANSFER",
      transferred_from: ["$RCAnonymousID:unknown"],
      transferred_to: ["$RCAnonymousID:new"],
      event_timestamp_ms: T0 + DAY,
    });
    expect(await customers(t)).toMatchObject([
      { appUserId: "$RCAnonymousID:unknown", kind: "free" },
    ]);
  });
});

describe("plusAccess", () => {
  const AFTER = PLUS.giftEndsAt + DAY;
  const actionCtx = (t: TestConvex) =>
    ({ runQuery: t.query, runMutation: t.mutation }) as unknown as ActionCtx;
  const plusAccess = async (
    ctx: ActionCtx,
    appUserId: string | undefined,
    now: number,
  ) => (await plusAccessMany(ctx, [appUserId], now)).get(appUserId);

  function stubRevenueCat(body: unknown, status = 200) {
    const calls: { url: string; auth: string }[] = [];
    vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
      calls.push({
        url,
        auth: (init.headers as Record<string, string>).authorization,
      });
      return new Response(JSON.stringify(body), { status });
    });
    return calls;
  }

  const yearlySubscriber = {
    subscriber: {
      entitlements: {
        plus: {
          product_identifier: "plus:yearly",
          purchase_date: new Date(AFTER - DAY).toISOString(),
          expires_date: new Date(AFTER + 364 * DAY).toISOString(),
        },
      },
      subscriptions: {
        "plus:yearly": { store: "play_store", is_sandbox: false },
      },
    },
  };

  test("without keys: the gift while it lasts, then free, and no lookups", async () => {
    const t = newTest();
    const calls = stubRevenueCat({});
    const ctx = actionCtx(t);
    expect(await plusAccess(ctx, USER, PLUS.giftEndsAt - 1)).toMatchObject({
      kind: "gift",
    });
    expect(await plusAccess(ctx, USER, AFTER)).toEqual({
      kind: "free",
      entitled: false,
    });
    expect(await plusAccess(ctx, undefined, AFTER)).toMatchObject({
      kind: "free",
    });
    expect(calls).toEqual([]);
  });

  test("looks an unknown id up once the gift is over and keeps the answer", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
    const calls = stubRevenueCat(yearlySubscriber);
    const ctx = actionCtx(t);

    expect(await plusAccess(ctx, USER, PLUS.giftEndsAt - 1)).toMatchObject({
      kind: "gift",
    });
    expect(calls).toEqual([]);

    expect(await plusAccess(ctx, USER, AFTER)).toMatchObject({
      kind: "yearly",
      entitled: true,
    });
    expect(calls).toEqual([
      {
        url: `https://api.revenuecat.com/v1/subscribers/${encodeURIComponent(USER)}`,
        auth: "Bearer sk_test",
      },
    ]);
    expect(await customers(t)).toMatchObject([
      {
        appUserId: USER,
        kind: "yearly",
        source: "lookup",
        store: "play_store",
      },
    ]);
    // trusted for a while, then asked again
    vi.setSystemTime(AFTER);
    await plusAccess(ctx, USER, AFTER + 60_000);
    expect(calls).toHaveLength(1);
  });

  test("a failed lookup reads as free and isn't kept", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
    stubRevenueCat({ code: 7225 }, 500);
    expect(await plusAccess(actionCtx(t), USER, AFTER)).toMatchObject({
      kind: "free",
    });
    expect(await customers(t)).toEqual([]);
  });

  test("webhook state wins over lookups, and lookups are capped per run", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    await send(t, {
      type: "NON_RENEWING_PURCHASE",
      product_id: "com.mihaicrisan.busucluj.lifetime",
      expiration_at_ms: null,
    });
    const calls = stubRevenueCat({ subscriber: { entitlements: {} } });
    const ids = Array.from({ length: 15 }, (_, i) => `$RCAnonymousID:${i}`);
    const access = await plusAccessMany(actionCtx(t), [USER, ...ids], AFTER);
    expect(access.get(USER)).toMatchObject({ kind: "lifetime" });
    expect(calls).toHaveLength(PLUS.lookupsPerRun);
    expect([...access.values()].filter((a) => a.entitled)).toHaveLength(1);

    await t.mutation(internal.plus.customers.cacheLookup, {
      appUserId: USER,
      customer: { kind: "free", willRenew: false, billingIssue: false },
    });
    expect(await plusAccess(actionCtx(t), USER, AFTER)).toMatchObject({
      kind: "lifetime",
    });
  });

  test("never looks up a malformed id", async () => {
    const t = newTest();
    vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
    const calls = stubRevenueCat(yearlySubscriber);
    expect(
      await plusAccess(actionCtx(t), "../v1/projects", AFTER),
    ).toMatchObject({
      kind: "free",
    });
    expect(calls).toEqual([]);
  });
});

describe("Lifetime on Play cancels a renewing subscription", () => {
  const iso = (at: number) => new Date(at).toISOString();
  const playLifetime = {
    id: "lifetime-1",
    type: "NON_RENEWING_PURCHASE",
    product_id: "lifetime",
    expiration_at_ms: null,
    store: "PLAY_STORE",
  };
  // Get Customer keys a Play subscription by its id, the base plan apart
  const subscriber = (fields: Record<string, unknown> = {}) => ({
    subscriber: {
      subscriptions: {
        plus: {
          store: "play_store",
          product_plan_identifier: "yearly",
          store_transaction_id: "GPA.3309-9122-6177-45730",
          purchase_date: iso(T0 - 10 * DAY),
          expires_date: iso(T0 + 355 * DAY),
          unsubscribe_detected_at: null,
          ...fields,
        },
        "com.mihaicrisan.busucluj.monthly": {
          store: "app_store",
          store_transaction_id: 170000869511114,
          expires_date: iso(T0 + 20 * DAY),
        },
      },
      non_subscriptions: { lifetime: [{ store: "play_store" }] },
    },
  });
  const cancelUrl = `https://api.revenuecat.com/v1/subscribers/${encodeURIComponent(USER)}/subscriptions/GPA.3309-9122-6177-45730/cancel`;

  // RevenueCat answers `lookup` and `cancel`; Sentry envelopes are kept apart
  function stubPlayRenewal(
    lookup: () => Response,
    cancel: () => Response = () => new Response("{}"),
  ) {
    const calls: string[] = [];
    const reported: { message?: { formatted?: string } }[] = [];
    vi.stubGlobal("fetch", async (url: string, init?: RequestInit) => {
      if (url.startsWith("https://sentry.test/")) {
        reported.push(JSON.parse(String(init?.body).split("\n")[2]));
        return new Response("{}");
      }
      const method = init?.method ?? "GET";
      calls.push(`${method} ${url}`);
      return method === "POST" ? cancel() : lookup();
    });
    return { calls, reported };
  }

  const setup = () => {
    vi.useFakeTimers();
    vi.setSystemTime(T0);
    vi.stubEnv("REVENUECAT_WEBHOOK_AUTH", AUTH);
    vi.stubEnv("SENTRY_DSN", "https://public@sentry.test/1");
    vi.stubEnv("SENTRY_ENVIRONMENT", "test");
    return newTest();
  };
  const settle = (t: TestConvex) =>
    t.finishAllScheduledFunctions(vi.runAllTimers);

  test("cancels the renewing yearly once, however often the event is retried", async () => {
    const t = setup();
    vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
    const { calls, reported } = stubPlayRenewal(() =>
      Response.json(subscriber()),
    );
    expect((await send(t, playLifetime)).status).toBe(200);
    expect((await send(t, playLifetime)).status).toBe(200);
    await settle(t);
    expect(calls).toEqual([
      `GET https://api.revenuecat.com/v1/subscribers/${encodeURIComponent(USER)}`,
      `POST ${cancelUrl}`,
    ]);
    expect(reported).toEqual([]);
    expect(await customers(t)).toMatchObject([{ kind: "lifetime" }]);
  });

  test("a subscription already cancelled isn't cancelled again", async () => {
    const t = setup();
    vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
    const { calls } = stubPlayRenewal(() =>
      Response.json(subscriber({ unsubscribe_detected_at: iso(T0 - DAY) })),
    );
    await send(t, playLifetime);
    await settle(t);
    expect(calls.filter((c) => c.startsWith("POST"))).toEqual([]);
  });

  test("Lifetime from the App Store, a Play subscription or another one-time product cancels nothing", async () => {
    const t = setup();
    vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
    const { calls } = stubPlayRenewal(() => Response.json(subscriber()));
    await send(t, {
      ...playLifetime,
      store: "APP_STORE",
      product_id: LIFETIME,
    });
    await send(t, {
      id: "yearly",
      store: "PLAY_STORE",
      product_id: "plus:yearly",
    });
    await send(t, { ...playLifetime, id: "tip", product_id: "tip_small" });
    await settle(t);
    expect(calls).toEqual([]);
  });

  test("paused or on hold still charges; no transaction id is skipped", () => {
    const past = iso(T0 - DAY);
    const ids = (fields: Record<string, unknown>) =>
      renewingOnPlay(subscriber({ expires_date: past, ...fields }), T0);
    expect(ids({})).toEqual([]);
    expect(ids({ auto_resume_date: iso(T0 + DAY) })).toEqual([
      "GPA.3309-9122-6177-45730",
    ]);
    expect(ids({ billing_issues_detected_at: past })).toHaveLength(1);
    expect(
      renewingOnPlay(subscriber({ store_transaction_id: null }), T0),
    ).toEqual([]);
  });

  test("without a secret key it logs, reports and skips", async () => {
    const t = setup();
    const warn = vi.spyOn(console, "warn").mockImplementation(() => {});
    const { calls, reported } = stubPlayRenewal(() =>
      Response.json(subscriber()),
    );
    expect((await send(t, playLifetime)).status).toBe(200);
    await settle(t);
    expect(calls).toEqual([]);
    expect(warn).toHaveBeenCalledWith(
      expect.stringContaining("no REVENUECAT_SECRET_KEY"),
      expect.anything(),
    );
    expect(reported).toMatchObject([
      {
        level: "warning",
        message: {
          formatted: "Play renewal not cancelled: no REVENUECAT_SECRET_KEY",
        },
      },
    ]);
    warn.mockRestore();
  });

  test("a refused cancel, a refused lookup or a network error never throws", async () => {
    vi.spyOn(console, "warn").mockImplementation(() => {});
    const cases: [() => Response, () => Response, string][] = [
      [
        () => Response.json(subscriber()),
        () => Response.json({ code: 7225 }, { status: 403 }),
        "cancel refused",
      ],
      [
        () => new Response("{}", { status: 401 }),
        () => new Response("{}"),
        "lookup failed",
      ],
      [
        () => {
          throw new TypeError("fetch failed");
        },
        () => new Response("{}"),
        "request failed",
      ],
    ];
    for (const [lookup, cancel, reason] of cases) {
      const t = setup();
      vi.stubEnv("REVENUECAT_SECRET_KEY", "sk_test");
      const { reported } = stubPlayRenewal(lookup, cancel);
      expect((await send(t, playLifetime)).status).toBe(200);
      await settle(t);
      expect(reported.map((r) => r.message?.formatted)).toEqual([
        `Play renewal not cancelled: ${reason}`,
      ]);
    }
    vi.restoreAllMocks();
  });
});
