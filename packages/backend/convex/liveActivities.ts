import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc, Id } from "./_generated/dataModel";
import {
  type ActionCtx,
  internalAction,
  internalMutation,
  internalQuery,
  mutation,
  type QueryCtx,
} from "./_generated/server";
import {
  type ApnsResult,
  apnsConfig,
  providerToken,
  sendLiveActivity,
  tokenIsDead,
  tokenRefused,
} from "./apns";
import { type ArrivalRow, placeVehicle, stopArrivalRows } from "./arrivals";
import { loadNetwork, type Network } from "./network";
import { isAppUserId, plusAccessMany } from "./plus/access";
import { PLUS } from "./plus/config";
import { stopTimetablePasses } from "./stopTimetable";

// iOS ends a Live Activity after 8 hours whatever we ask
const MAX_DURATION_MS = 8 * 60 * 60_000;
// a device clock this far ahead still registers
const CLOCK_SKEW_MS = 10 * 60_000;
// hex, as the app formats ActivityKit's push token
const PUSH_TOKEN = /^(?:[0-9a-f]{2}){32,256}$/i;
const MAX_ACTIVITIES = 1000;
const MAX_PER_STOP = 50;

const MIN_PUSH_INTERVAL_MS = 30_000;
// an unchanged activity is sent again this often, before it goes stale
const REFRESH_AFTER_MS = 120_000;
const STALE_AFTER_S = 180;
const DISMISS_AFTER_S = 60;
// a followed bus this close gets high-priority pushes
const URGENT_MS = 2 * 60_000;
const STATION_LINES = 3;
// the app reads a bus this close as "now", and drops it this long past
const DUE_MS = 30_000;
// a position this recent counts down live; up to ESTIMATE_MS it's an
// estimated clock time; older, the line falls back on the timetable
const COUNTDOWN_MS = 2 * 60_000;
const ESTIMATE_MS = 10 * 60_000;

// longer than an APNs request may take (apns.ts times out at 10 s)
const LEASE_MS = 30_000;
// an end that doesn't get through by then is given up and the token deleted
const END_DEADLINE_MS = 5 * 60_000;
const PLAN_BATCH_STOPS = 8;

export async function hasLiveActivities(ctx: QueryCtx, now: number) {
  const next = await ctx.db
    .query("liveActivities")
    .withIndex("by_expires", (q) => q.gt("expiresAt", now))
    .first();
  return next !== null;
}

// Convex wants object args, so the bus-needs-a-vehicle rule is checked here
// rather than by a union; the table itself is one.
export const start = mutation({
  args: {
    platform: v.literal("ios"),
    pushToken: v.string(),
    kind: v.union(v.literal("station"), v.literal("bus")),
    stopId: v.number(),
    vehicleId: v.optional(v.string()),
    // shown by the app, not needed here
    stationName: v.string(),
    routeShortName: v.optional(v.string()),
    expiresAt: v.number(),
    // RevenueCat's app user id; builds before Busu+ don't send it
    appUserId: v.optional(v.string()),
  },
  returns: v.string(),
  handler: async (ctx, args): Promise<string> => {
    const now = Date.now();
    if (!PUSH_TOKEN.test(args.pushToken)) throw new Error("bad push token");
    if (args.appUserId !== undefined && !isAppUserId(args.appUserId)) {
      throw new Error("bad app user id");
    }
    if (!Number.isFinite(args.expiresAt) || args.expiresAt <= now) {
      throw new Error("expiresAt is in the past");
    }
    if (args.expiresAt > now + MAX_DURATION_MS + CLOCK_SKEW_MS) {
      throw new Error("expiresAt is more than 8 hours away");
    }
    const stop = await ctx.db
      .query("stops")
      .withIndex("by_stop_id", (q) => q.eq("stopId", args.stopId))
      .first();
    if (!stop) throw new Error("unknown stop");
    const vehicleId =
      args.kind === "bus" && args.vehicleId !== undefined
        ? ctx.db.normalizeId("vehicles", args.vehicleId)
        : null;
    if (args.kind === "bus" && !(vehicleId && (await ctx.db.get(vehicleId)))) {
      throw new Error("unknown vehicle");
    }

    // one activity per token: a re-registration replaces the old row
    const sameToken = await ctx.db
      .query("liveActivities")
      .withIndex("by_token", (q) => q.eq("pushToken", args.pushToken))
      .collect();
    for (const row of sameToken) await ctx.db.delete(row._id);
    const [atStop, all] = await Promise.all([
      ctx.db
        .query("liveActivities")
        .withIndex("by_stop", (q) => q.eq("stopId", args.stopId))
        .take(MAX_PER_STOP),
      ctx.db.query("liveActivities").take(MAX_ACTIVITIES),
    ]);
    if (atStop.length >= MAX_PER_STOP || all.length >= MAX_ACTIVITIES) {
      throw new Error("too many live activities");
    }

    const row = {
      platform: args.platform,
      pushToken: args.pushToken,
      stopId: args.stopId,
      expiresAt: Math.min(args.expiresAt, now + MAX_DURATION_MS),
      ...(args.appUserId !== undefined && { appUserId: args.appUserId }),
    };
    return await ctx.db.insert(
      "liveActivities",
      vehicleId
        ? { ...row, kind: "bus", vehicleId }
        : { ...row, kind: "station" },
    );
  },
});

export const updateToken = mutation({
  args: { id: v.string(), pushToken: v.string() },
  returns: v.null(),
  handler: async (ctx, { id, pushToken }): Promise<null> => {
    if (!PUSH_TOKEN.test(pushToken)) throw new Error("bad push token");
    const rowId = ctx.db.normalizeId("liveActivities", id);
    if (rowId && (await ctx.db.get(rowId))) {
      await ctx.db.patch(rowId, { pushToken });
    }
    return null;
  },
});

// also deletes the push token: it stays on the server only while the
// activity runs
export const end = mutation({
  args: { id: v.string() },
  returns: v.null(),
  handler: async (ctx, { id }): Promise<null> => {
    const rowId = ctx.db.normalizeId("liveActivities", id);
    if (rowId && (await ctx.db.get(rowId))) await ctx.db.delete(rowId);
    return null;
  },
});

const seconds = (ms: number) => Math.round(ms / 1000);
const minute = (ms: number) => Math.round(ms / 60_000);
const isDue = (arrivesAt: number, now: number) => arrivesAt - now < DUE_MS;

export type RowSource = "live" | "estimated" | "scheduled";

export type StationRow = {
  line: string;
  routeType: number;
  arrivesAt: number;
  source: RowSource;
  // a scheduled row at the line's first stop: the published departure itself
  exact: boolean;
};

const RANK: Record<RowSource, number> = { live: 2, estimated: 1, scheduled: 0 };

// The next bus of each line: live while its position is under two minutes
// old, an estimate up to ten, else the timetable's next pass. Rows stay until
// 30 s past their time, soonest first.
export function stationRows(
  arrivals: Pick<
    ArrivalRow,
    "routeShortName" | "routeType" | "arrivesAt" | "positionAt"
  >[],
  scheduled: {
    routeShortName: string;
    routeType: number;
    at: number;
    exact: boolean;
  }[],
  now: number,
): StationRow[] {
  const lines = new Map<string, StationRow>();
  const consider = (row: StationRow, at: number) => {
    if (now - at >= DUE_MS) return;
    const current = lines.get(row.line);
    if (
      !current ||
      RANK[row.source] > RANK[current.source] ||
      (row.source === current.source && row.arrivesAt < current.arrivesAt)
    ) {
      lines.set(row.line, row);
    }
  };
  for (const a of arrivals) {
    const age = now - a.positionAt;
    if (age > ESTIMATE_MS) continue;
    consider(
      {
        line: a.routeShortName,
        routeType: a.routeType,
        arrivesAt: seconds(a.arrivesAt),
        source: age <= COUNTDOWN_MS ? "live" : "estimated",
        exact: false,
      },
      a.arrivesAt,
    );
  }
  for (const s of scheduled) {
    consider(
      {
        line: s.routeShortName,
        routeType: s.routeType,
        arrivesAt: seconds(s.at),
        source: "scheduled",
        exact: s.exact,
      },
      s.at,
    );
  }
  return [...lines.values()]
    .sort((a, b) => a.arrivesAt - b.arrivesAt || a.line.localeCompare(b.line))
    .slice(0, STATION_LINES);
}

export type BusView =
  | {
      status: "approaching";
      arrivesAt: number;
      atStop: boolean;
      fresh: boolean;
    }
  | { status: "passed" }
  | { status: "lost" };

export type View =
  | { kind: "station"; rows: StationRow[] }
  | { kind: "bus"; bus: BusView };

export type Push = {
  event: "update" | "end";
  priority: 5 | 10;
  hash: string;
  payload: { aps: Record<string, unknown> };
};

type Sent = Pick<
  Doc<"liveActivities">,
  "expiresAt" | "lastSentHash" | "lastSentAt" | "endingSince"
>;

// What an activity shows now, and how it ages on the phone.
type Shown = {
  content: object;
  hash: string;
  staleDate: number;
  priority: 5 | 10;
  // a followed bus at or past the stop: the activity is done
  arrived: boolean;
  // sent again unchanged so it doesn't go stale while still true
  refresh: boolean;
};

function show(view: View, now: number): Shown | null {
  const updatedAt = seconds(now);
  const staleDate = updatedAt + STALE_AFTER_S;
  if (view.kind === "station") {
    return {
      content: { rows: view.rows, updatedAt },
      hash: view.rows
        .map(
          (r) =>
            `${r.line}:${r.routeType}:${minute(r.arrivesAt * 1000)}:${r.source}:${isDue(r.arrivesAt * 1000, now)}`,
        )
        .join("|"),
      staleDate,
      priority: 5,
      arrived: false,
      refresh: true,
    };
  }

  const { bus } = view;
  if (bus.status === "lost") return null;
  if (bus.status === "passed" || bus.atStop) {
    const arrivesAt = bus.status === "approaching" ? bus.arrivesAt : now;
    return {
      content: { arrivesAt: seconds(arrivesAt), atStation: true, updatedAt },
      hash: "arrived",
      staleDate,
      priority: 10,
      arrived: true,
      refresh: false,
    };
  }
  return {
    content: { arrivesAt: seconds(bus.arrivesAt), atStation: false, updatedAt },
    hash: `${minute(bus.arrivesAt)}:${isDue(bus.arrivesAt, now)}:${bus.fresh}`,
    // once the countdown hits zero only the stale flag stops it counting up,
    // and a position over two minutes old is no countdown to vouch for
    staleDate: bus.fresh
      ? Math.min(staleDate, seconds(bus.arrivesAt) - 30)
      : updatedAt,
    priority: bus.arrivesAt - now <= URGENT_MS ? 10 : 5,
    arrived: false,
    refresh: bus.fresh,
  };
}

function payload(
  event: "update" | "end",
  shown: Pick<Shown, "content" | "staleDate">,
  now: number,
) {
  return {
    aps: {
      timestamp: seconds(now),
      event,
      "content-state": shown.content,
      "stale-date": shown.staleDate,
      ...(event === "end" && {
        "dismissal-date": seconds(now) + DISMISS_AFTER_S,
      }),
    },
  };
}

// What to send an activity this tick, if anything. An end when the followed
// bus arrives, at expiry, or again while an earlier end didn't get through.
// Otherwise an update when what it shows changed or it's about to go stale,
// at most every 30 s.
export function decide(row: Sent, view: View, now: number): Push | null {
  const shown = show(view, now);
  if (shown?.arrived || row.endingSince !== undefined || now >= row.expiresAt) {
    const updatedAt = seconds(now);
    const last = shown ?? {
      content: { arrivesAt: updatedAt, atStation: false, updatedAt },
      hash: "lost",
      staleDate: updatedAt + STALE_AFTER_S,
    };
    return {
      event: "end",
      priority: shown?.arrived ? 10 : 5,
      hash: last.hash,
      payload: payload("end", last, now),
    };
  }
  if (!shown) return null;
  const sinceSent =
    row.lastSentAt === undefined ? Infinity : now - row.lastSentAt;
  if (sinceSent < MIN_PUSH_INTERVAL_MS) return null;
  const changed = shown.hash !== row.lastSentHash;
  if (!changed && !(shown.refresh && sinceSent >= REFRESH_AFTER_MS)) {
    return null;
  }
  return {
    event: "update",
    priority: shown.priority,
    hash: shown.hash,
    payload: payload("update", shown, now),
  };
}

async function busView(
  ctx: QueryCtx,
  network: Network,
  vehicleId: string,
  arrivals: ArrivalRow[],
): Promise<BusView> {
  const arrival = arrivals.find((a) => a.vehicleId === vehicleId);
  if (arrival) {
    return {
      status: "approaching",
      arrivesAt: arrival.arrivesAt,
      atStop: arrival.atStop,
      fresh: network.now - arrival.positionAt <= COUNTDOWN_MS,
    };
  }
  const id = ctx.db.normalizeId("vehicles", vehicleId);
  const vehicle = id && (await ctx.db.get(id));
  // seen just now on its route, yet no longer headed here: it went past
  const placed =
    vehicle && (await placeVehicle(ctx, network, vehicle, COUNTDOWN_MS));
  return placed ? { status: "passed" } : { status: "lost" };
}

type Plan = {
  id: Id<"liveActivities">;
  pushToken: string;
  lastSentAt?: number;
  appUserId?: string;
  push: Push;
};

// The pushes due to the activities at these stops, arrivals and timetable
// computed once per stop. Leased activities are someone else's this tick.
export const plan = internalQuery({
  args: { stopIds: v.array(v.number()), now: v.number() },
  handler: async (ctx, { stopIds, now }): Promise<Plan[]> => {
    const network = await loadNetwork(ctx, now);
    const plans: Plan[] = [];
    for (const stopId of stopIds) {
      const rows = (
        await ctx.db
          .query("liveActivities")
          .withIndex("by_stop", (q) => q.eq("stopId", stopId))
          .collect()
      ).filter((row) => (row.leaseUntil ?? 0) <= now);
      if (rows.length === 0) continue;
      const arrivals = await stopArrivalRows(ctx, network, stopId, ESTIMATE_MS);
      const scheduled = rows.some((row) => row.kind === "station")
        ? await stopTimetablePasses(ctx, network, stopId)
        : [];
      for (const row of rows) {
        const view: View =
          row.kind === "station"
            ? { kind: "station", rows: stationRows(arrivals, scheduled, now) }
            : {
                kind: "bus",
                bus: await busView(ctx, network, row.vehicleId, arrivals),
              };
        const push = decide(row, view, now);
        if (push) {
          plans.push({
            id: row._id,
            pushToken: row.pushToken,
            lastSentAt: row.lastSentAt,
            appUserId: row.appUserId,
            push,
          });
        }
      }
    }
    return plans;
  },
});

// Deletes activities whose end is overdue, delivered or not (and, with no
// sender, every expired one), so a token never outlives its activity by more
// than the end deadline. Returns the stops still being watched.
export const purge = internalMutation({
  args: { inert: v.boolean() },
  handler: async (ctx, { inert }): Promise<number[]> => {
    const now = Date.now();
    const rows = await ctx.db.query("liveActivities").take(MAX_ACTIVITIES);
    const stopIds = new Set<number>();
    for (const row of rows) {
      const endBy = Math.min(
        row.expiresAt + (inert ? 0 : END_DEADLINE_MS),
        (row.endingSince ?? Infinity) + END_DEADLINE_MS,
      );
      if (now >= endBy) await ctx.db.delete(row._id);
      else stopIds.add(row.stopId);
    }
    return [...stopIds];
  },
});

const eventValidator = v.union(v.literal("update"), v.literal("end"));

// Takes each planned push for this run unless another run holds it, sent
// something or got a new token since it was planned. The first end claimed
// starts the deadline: the token is deleted by then, sent or not.
export const claim = internalMutation({
  args: {
    lease: v.string(),
    plans: v.array(
      v.object({
        id: v.id("liveActivities"),
        pushToken: v.string(),
        lastSentAt: v.optional(v.number()),
        event: eventValidator,
      }),
    ),
  },
  handler: async (ctx, { lease, plans }): Promise<Id<"liveActivities">[]> => {
    const now = Date.now();
    const claimed: Id<"liveActivities">[] = [];
    for (const { id, pushToken, lastSentAt, event } of plans) {
      const row = await ctx.db.get(id);
      if (
        !row ||
        (row.leaseUntil ?? 0) > now ||
        row.pushToken !== pushToken ||
        row.lastSentAt !== lastSentAt
      ) {
        continue;
      }
      const ending = event === "end" && row.endingSince === undefined;
      await ctx.db.patch(id, {
        leaseId: lease,
        leaseUntil: now + LEASE_MS,
        ...(ending && { endingSince: now }),
      });
      if (ending) {
        await ctx.scheduler.runAt(
          now + END_DEADLINE_MS,
          internal.liveActivities.endOverdue,
          { id },
        );
      }
      claimed.push(id);
    }
    return claimed;
  },
});

export const endOverdue = internalMutation({
  args: { id: v.id("liveActivities") },
  handler: async (ctx, { id }) => {
    const row = await ctx.db.get(id);
    if (
      row?.endingSince !== undefined &&
      Date.now() >= row.endingSince + END_DEADLINE_MS
    ) {
      await ctx.db.delete(id);
    }
  },
});

const outcomeValidator = v.union(
  v.literal("sent"),
  v.literal("dead"),
  v.literal("failed"),
);

// Records what this run's sends did, for the activities it still holds: an
// end is deleted once delivered, an undelivered one retried until its
// deadline; a dead token is deleted either way. A send to a token the app
// has since replaced says nothing about the new one.
export const settle = internalMutation({
  args: {
    lease: v.string(),
    sentAt: v.number(),
    outcomes: v.array(
      v.object({
        id: v.id("liveActivities"),
        pushToken: v.string(),
        event: eventValidator,
        hash: v.string(),
        outcome: outcomeValidator,
      }),
    ),
  },
  handler: async (ctx, { lease, sentAt, outcomes }) => {
    for (const { id, pushToken, event, hash, outcome } of outcomes) {
      const row = await ctx.db.get(id);
      if (!row || row.leaseId !== lease) continue;
      const released = { leaseId: undefined, leaseUntil: undefined };
      if (row.pushToken !== pushToken || outcome === "failed") {
        await ctx.db.patch(id, released);
      } else if (outcome === "dead" || event === "end") {
        await ctx.db.delete(id);
      } else {
        await ctx.db.patch(id, {
          ...released,
          lastSentHash: hash,
          lastSentAt: sentAt,
        });
      }
    }
  },
});

function outcomeOf(result: ApnsResult | null) {
  if (result?.status === 200) return "sent" as const;
  if (result && tokenIsDead(result)) return "dead" as const;
  if (result) console.warn("APNs rejected a Live Activity push:", result);
  return "failed" as const;
}

// Live Activity updates are Busu+: once the gift is over, only entitled
// activities get them. Ends always go out.
async function entitledPlans(ctx: ActionCtx, plans: Plan[], now: number) {
  if (now < PLUS.giftEndsAt) return plans;
  const access = await plusAccessMany(
    ctx,
    plans.map((p) => p.appUserId),
    now,
  );
  return plans.filter(
    (p) => p.push.event === "end" || access.get(p.appUserId)?.entitled,
  );
}

// Runs after every vehicles sync while activities exist, and every minute
// from cron so expiries end even while the sync is idle.
export const push = internalAction({
  args: {},
  handler: async (ctx): Promise<void> => {
    const config = apnsConfig();
    const stopIds = await ctx.runMutation(internal.liveActivities.purge, {
      inert: !config,
    });
    if (stopIds.length === 0) return;
    if (!config) {
      console.warn("APNs sender inert: an APNS_* env var is missing");
      return;
    }

    const now = Date.now();
    const lease = crypto.randomUUID();
    let jwt: string | undefined;
    for (let i = 0; i < stopIds.length; i += PLAN_BATCH_STOPS) {
      const plans = await entitledPlans(
        ctx,
        await ctx.runQuery(internal.liveActivities.plan, {
          stopIds: stopIds.slice(i, i + PLAN_BATCH_STOPS),
          now,
        }),
        now,
      );
      if (plans.length === 0) continue;
      const claimed = new Set(
        await ctx.runMutation(internal.liveActivities.claim, {
          lease,
          plans: plans.map(({ id, pushToken, lastSentAt, push }) => ({
            id,
            pushToken,
            lastSentAt,
            event: push.event,
          })),
        }),
      );
      const mine = plans.filter((p) => claimed.has(p.id));
      if (mine.length === 0) continue;

      jwt ??= await providerToken(ctx, config, now);
      const token = jwt;
      const results = await Promise.all(
        mine.map(({ pushToken, push }) =>
          sendLiveActivity(config, token, { pushToken, ...push }).catch(
            (error) => {
              console.error("APNs send failed:", error);
              return null;
            },
          ),
        ),
      );
      if (results.some((result) => result && tokenRefused(result))) {
        await ctx.runMutation(internal.apns.dropToken, {});
        jwt = undefined;
      }
      await ctx.runMutation(internal.liveActivities.settle, {
        lease,
        sentAt: now,
        outcomes: mine.map(({ id, pushToken, push }, k) => ({
          id,
          pushToken,
          event: push.event,
          hash: push.hash,
          outcome: outcomeOf(results[k]),
        })),
      });
    }
  },
});
