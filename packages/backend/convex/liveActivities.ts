import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc, Id } from "./_generated/dataModel";
import {
  internalAction,
  internalMutation,
  internalQuery,
  mutation,
  type QueryCtx,
} from "./_generated/server";
import {
  apnsConfig,
  providerToken,
  sendLiveActivity,
  tokenIsDead,
  tokenRefused,
} from "./apns";
import { type ArrivalRow, stopArrivalRows } from "./arrivals";
import { stopTimetablePasses } from "./queries";
import { isFresh } from "./vehicles";

// iOS ends a Live Activity after 8 hours whatever we ask
const MAX_DURATION_MS = 8 * 60 * 60_000;
const MIN_PUSH_INTERVAL_MS = 30_000;
const STALE_AFTER_S = 180;
// a live countdown goes stale this long before it reaches zero, so it never
// counts back up
const DUE_MARGIN_S = 30;
const DISMISS_AFTER_S = 60;
// a followed bus this close gets high-priority pushes
const URGENT_MS = 2 * 60_000;
const STATION_LINES = 3;

export async function hasLiveActivities(ctx: QueryCtx, now: number) {
  const next = await ctx.db
    .query("liveActivities")
    .withIndex("by_expires", (q) => q.gt("expiresAt", now))
    .first();
  return next !== null;
}

export const start = mutation({
  args: {
    platform: v.literal("ios"),
    pushToken: v.string(),
    kind: v.union(v.literal("station"), v.literal("bus")),
    stopId: v.number(),
    stationName: v.string(),
    vehicleId: v.optional(v.string()),
    routeShortName: v.optional(v.string()),
    expiresAt: v.number(),
  },
  handler: async (ctx, args): Promise<string> => {
    const now = Date.now();
    if (args.expiresAt <= now) throw new Error("expiresAt is in the past");
    // one activity per token: a re-registration replaces the old row
    const sameToken = await ctx.db
      .query("liveActivities")
      .withIndex("by_token", (q) => q.eq("pushToken", args.pushToken))
      .collect();
    for (const row of sameToken) await ctx.db.delete(row._id);
    return await ctx.db.insert("liveActivities", {
      ...args,
      expiresAt: Math.min(args.expiresAt, now + MAX_DURATION_MS),
    });
  },
});

export const updateToken = mutation({
  args: { id: v.string(), pushToken: v.string() },
  handler: async (ctx, { id, pushToken }): Promise<null> => {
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
  handler: async (ctx, { id }): Promise<null> => {
    const rowId = ctx.db.normalizeId("liveActivities", id);
    if (rowId && (await ctx.db.get(rowId))) await ctx.db.delete(rowId);
    return null;
  },
});

const seconds = (ms: number) => Math.round(ms / 1000);
const minute = (ms: number) => Math.round(ms / 60_000);

export type StationRow = {
  line: string;
  routeType: number;
  arrivesAt: number;
  live: boolean;
};

// The next bus of each line, live where one is on its way, else the
// timetable's next pass; only times still ahead, soonest first.
export function stationRows(
  arrivals: Pick<ArrivalRow, "routeShortName" | "routeType" | "arrivesAt">[],
  scheduled: { routeShortName: string; routeType: number; at: number }[],
  now: number,
): StationRow[] {
  const lines = new Map<string, StationRow>();
  const consider = (row: StationRow, at: number) => {
    const current = lines.get(row.line);
    if (at <= now) return;
    if (
      !current ||
      (row.live && !current.live) ||
      (row.live === current.live && row.arrivesAt < current.arrivesAt)
    ) {
      lines.set(row.line, row);
    }
  };
  for (const a of arrivals) {
    consider(
      {
        line: a.routeShortName,
        routeType: a.routeType,
        arrivesAt: seconds(a.arrivesAt),
        live: true,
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
        live: false,
      },
      s.at,
    );
  }
  return [...lines.values()]
    .sort((a, b) => a.arrivesAt - b.arrivesAt || a.line.localeCompare(b.line))
    .slice(0, STATION_LINES);
}

export type BusView =
  | { status: "approaching"; arrivesAt: number; atStop: boolean }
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
  "expiresAt" | "lastSentHash" | "lastSentAt"
>;

function payload(
  event: "update" | "end",
  contentState: object,
  now: number,
  staleDate: number,
) {
  return {
    aps: {
      timestamp: seconds(now),
      event,
      "content-state": contentState,
      "stale-date": staleDate,
      ...(event === "end" && {
        "dismissal-date": seconds(now) + DISMISS_AFTER_S,
      }),
    },
  };
}

const staleBefore = (fresh: number, arrivesAt: number | undefined) =>
  arrivesAt === undefined ? fresh : Math.min(fresh, arrivesAt - DUE_MARGIN_S);

// What to send an activity this tick, if anything: an update when what it
// shows changed (and the last push is 30 s old), an end at expiry or when the
// followed bus reaches or passes the stop.
export function decide(row: Sent, view: View, now: number): Push | null {
  const updatedAt = seconds(now);
  const fresh = updatedAt + STALE_AFTER_S;
  const expired = now >= row.expiresAt;
  const throttled =
    row.lastSentAt !== undefined && now - row.lastSentAt < MIN_PUSH_INTERVAL_MS;

  if (view.kind === "station") {
    const content = { rows: view.rows, updatedAt };
    const firstLive = view.rows.find((r) => r.live)?.arrivesAt;
    const staleDate = staleBefore(fresh, firstLive);
    const hash = view.rows
      .map(
        (r) =>
          `${r.line}:${r.routeType}:${minute(r.arrivesAt * 1000)}:${r.live}`,
      )
      .join("|");
    if (expired) {
      return {
        event: "end",
        priority: 5,
        hash,
        payload: payload("end", content, now, staleDate),
      };
    }
    if (hash === row.lastSentHash || throttled) return null;
    return {
      event: "update",
      priority: 5,
      hash,
      payload: payload("update", content, now, staleDate),
    };
  }

  const { bus } = view;
  if (bus.status === "passed" || (bus.status === "approaching" && bus.atStop)) {
    const arrivesAt = bus.status === "approaching" ? bus.arrivesAt : now;
    const content = {
      arrivesAt: seconds(arrivesAt),
      atStation: true,
      updatedAt,
    };
    return {
      event: "end",
      priority: 10,
      hash: "arrived",
      payload: payload("end", content, now, fresh),
    };
  }
  if (bus.status === "lost") {
    if (!expired) return null;
    const content = { arrivesAt: updatedAt, atStation: false, updatedAt };
    return {
      event: "end",
      priority: 5,
      hash: "lost",
      payload: payload("end", content, now, fresh),
    };
  }

  const content = {
    arrivesAt: seconds(bus.arrivesAt),
    atStation: false,
    updatedAt,
  };
  const staleDate = staleBefore(fresh, seconds(bus.arrivesAt));
  const hash = String(minute(bus.arrivesAt));
  if (expired) {
    return {
      event: "end",
      priority: 5,
      hash,
      payload: payload("end", content, now, staleDate),
    };
  }
  if (hash === row.lastSentHash || throttled) return null;
  const priority = bus.arrivesAt - now <= URGENT_MS ? 10 : 5;
  return {
    event: "update",
    priority,
    hash,
    payload: payload("update", content, now, staleDate),
  };
}

async function busView(
  ctx: QueryCtx,
  row: Doc<"liveActivities">,
  arrivals: ArrivalRow[],
  now: number,
): Promise<BusView> {
  const arrival = arrivals.find((a) => a.vehicleId === row.vehicleId);
  if (arrival) {
    return {
      status: "approaching",
      arrivesAt: arrival.arrivesAt,
      atStop: arrival.atStop,
    };
  }
  const vehicleId =
    row.vehicleId && ctx.db.normalizeId("vehicles", row.vehicleId);
  const vehicle = vehicleId ? await ctx.db.get(vehicleId) : null;
  // still reporting, yet no longer headed here: it went past
  return vehicle && isFresh(vehicle.timestamp, now)
    ? { status: "passed" }
    : { status: "lost" };
}

type Plan = {
  id: Id<"liveActivities">;
  pushToken: string;
  expired: boolean;
  push: Push | null;
};

// Every activity with the push it's due, arrivals computed once per stop.
export const plan = internalQuery({
  args: { now: v.number() },
  handler: async (ctx, { now }): Promise<Plan[]> => {
    const rows = await ctx.db.query("liveActivities").collect();
    const arrivalsByStop = new Map<number, Promise<ArrivalRow[]>>();
    const stopArrivals = (stopId: number) => {
      let arrivals = arrivalsByStop.get(stopId);
      if (!arrivals) {
        arrivals = stopArrivalRows(ctx, stopId, now);
        arrivalsByStop.set(stopId, arrivals);
      }
      return arrivals;
    };

    return await Promise.all(
      rows.map(async (row) => {
        const arrivals = await stopArrivals(row.stopId);
        const view: View =
          row.kind === "station"
            ? {
                kind: "station",
                rows: stationRows(
                  arrivals,
                  await stopTimetablePasses(ctx, row.stopId, now),
                  now,
                ),
              }
            : { kind: "bus", bus: await busView(ctx, row, arrivals, now) };
        return {
          id: row._id,
          pushToken: row.pushToken,
          expired: now >= row.expiresAt,
          push: decide(row, view, now),
        };
      }),
    );
  },
});

// Runs after every vehicles sync while activities exist, and every minute
// from cron so expiries end even while the sync is idle.
export const push = internalAction({
  args: {},
  handler: async (ctx): Promise<void> => {
    const now = Date.now();
    const plans: Plan[] = await ctx.runQuery(internal.liveActivities.plan, {
      now,
    });
    if (plans.length === 0) return;
    const config = apnsConfig();
    if (!config) {
      const expired = plans.filter((p) => p.expired).map((p) => p.id);
      await ctx.runMutation(internal.liveActivities.settle, {
        sent: [],
        remove: expired,
      });
      return;
    }

    if (!plans.some((p) => p.push)) return;
    const jwt = await providerToken(ctx, config, now);
    const outcomes = await Promise.all(
      plans.flatMap(({ id, pushToken, push }) =>
        push
          ? [
              sendLiveActivity(config, jwt, { pushToken, ...push })
                .catch((error) => {
                  console.error("APNs send failed:", error);
                  return null;
                })
                .then((result) => ({ id, push, result })),
            ]
          : [],
      ),
    );
    // an end is sent once, delivered or not
    const sent: { id: Id<"liveActivities">; hash: string }[] = [];
    const remove: Id<"liveActivities">[] = [];
    for (const { id, push, result } of outcomes) {
      if (push.event === "end") remove.push(id);
      if (!result) continue;
      if (result.status === 200) {
        if (push.event === "update") sent.push({ id, hash: push.hash });
      } else if (tokenIsDead(result)) {
        remove.push(id);
      } else {
        console.warn("APNs rejected a Live Activity push:", result);
      }
    }
    if (outcomes.some(({ result }) => result && tokenRefused(result))) {
      await ctx.runMutation(internal.apns.dropToken, {});
    }
    await ctx.runMutation(internal.liveActivities.settle, {
      sent,
      remove,
      sentAt: now,
    });
  },
});

export const settle = internalMutation({
  args: {
    sent: v.array(v.object({ id: v.id("liveActivities"), hash: v.string() })),
    remove: v.array(v.id("liveActivities")),
    sentAt: v.optional(v.number()),
  },
  handler: async (ctx, { sent, remove, sentAt = Date.now() }) => {
    for (const { id, hash } of sent) {
      if (await ctx.db.get(id)) {
        await ctx.db.patch(id, { lastSentHash: hash, lastSentAt: sentAt });
      }
    }
    for (const id of remove) {
      if (await ctx.db.get(id)) await ctx.db.delete(id);
    }
  },
});
