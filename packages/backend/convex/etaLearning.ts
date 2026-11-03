import { type Infer, v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc } from "./_generated/dataModel";
import {
  internalMutation,
  internalQuery,
  type MutationCtx,
} from "./_generated/server";
import { cityBuckets, orderedStops } from "./arrivals";
import {
  ALL_HOURS,
  addSample,
  buildChain,
  type Chain,
  learnedSeconds,
  MIN_SAMPLES,
  OFF_ROUTE_KM,
  predictSeconds,
  project,
  type SegmentEstimate,
  type SegmentLookup,
  segmentSamples,
  stopPasses,
} from "./etaModel";
import { hasLiveActivities } from "./liveActivities";

// a share of moving buses carries a prediction, checked when they pass the
// stop: enough for accuracy stats, few writes
const PREDICTION_RATE = 0.2;
const PREDICTION_MAX_STOPS_AHEAD = 12;

const DAY_MS = 24 * 60 * 60_000;
const KEEP_ERRORS_MS = 14 * DAY_MS;
const KEEP_PROGRESS_MS = DAY_MS;
// segments nobody drove for this long left the network (re-routed lines)
const KEEP_SEGMENTS_MS = 60 * DAY_MS;
const CLEANUP_BATCH = 2000;

const fix = v.object({ lat: v.number(), lon: v.number(), at: v.number() });

// one vehicle between two consecutive fixes on the same trip
export const moveValidator = v.object({
  label: v.string(),
  tripId: v.string(),
  from: fix,
  to: fix,
});
export type Move = Infer<typeof moveValidator>;

type TripModel = {
  routeId: number;
  shapeId: string;
  bucket: number;
  chain: Chain;
};

type StatEntry = {
  doc?: Doc<"segmentStats">;
  estimate?: SegmentEstimate;
  dirty: boolean;
};

const statKey = (bucket: number, from: number, to: number) =>
  `${bucket}:${from}>${to}`;

// Learned segment estimates of the shapes this tick touches, loaded once
// and written back only where a sample landed.
function segmentStore(ctx: MutationCtx, now: number) {
  const shapes = new Map<
    string,
    { model: TripModel; entries: Promise<Map<string, StatEntry>> }
  >();

  const load = (model: TripModel) => {
    let shape = shapes.get(model.shapeId);
    if (!shape) {
      const entries = Promise.all(
        [model.bucket, ALL_HOURS].map((bucket) =>
          ctx.db
            .query("segmentStats")
            .withIndex("by_shape_bucket", (q) =>
              q.eq("shapeId", model.shapeId).eq("bucket", bucket),
            )
            .collect(),
        ),
      ).then(
        (rows) =>
          new Map(
            rows
              .flat()
              .map((doc): [string, StatEntry] => [
                statKey(doc.bucket, doc.fromStopId, doc.toStopId),
                { doc, estimate: doc, dirty: false },
              ]),
          ),
      );
      shape = { model, entries };
      shapes.set(model.shapeId, shape);
    }
    return shape.entries;
  };

  return {
    async lookup(model: TripModel): Promise<SegmentLookup> {
      const entries = await load(model);
      return (from, to) =>
        learnedSeconds(
          entries.get(statKey(model.bucket, from, to))?.estimate,
          entries.get(statKey(ALL_HOURS, from, to))?.estimate,
        );
    },

    async record(
      model: TripModel,
      sample: { fromStopId: number; toStopId: number; seconds: number },
    ) {
      const entries = await load(model);
      for (const bucket of [model.bucket, ALL_HOURS]) {
        const key = statKey(bucket, sample.fromStopId, sample.toStopId);
        const entry = entries.get(key) ?? { dirty: false };
        entry.estimate = addSample(entry.estimate, sample.seconds);
        entry.dirty = true;
        entries.set(key, entry);
      }
    },

    async flush() {
      let written = 0;
      for (const { model, entries } of shapes.values()) {
        for (const [key, entry] of await entries) {
          if (!entry.dirty || !entry.estimate) continue;
          const { seconds, samples } = entry.estimate;
          if (entry.doc) {
            await ctx.db.patch(entry.doc._id, {
              seconds,
              samples,
              updatedAt: now,
            });
          } else {
            const [bucket, fromStopId, toStopId] = key
              .split(/[:>]/)
              .map(Number);
            await ctx.db.insert("segmentStats", {
              routeId: model.routeId,
              shapeId: model.shapeId,
              fromStopId,
              toStopId,
              bucket,
              seconds,
              samples,
              updatedAt: now,
            });
          }
          written++;
        }
      }
      return written;
    },
  };
}

// Per sync tick: turns each vehicle's movement into stop passes, learns the
// time between consecutive passes, and checks pending predictions.
export const learn = internalMutation({
  args: { moves: v.array(moveValidator) },
  handler: async (ctx, { moves }) => {
    const now = Date.now();
    const result = { samples: 0, resolved: 0, segmentsWritten: 0 };
    if (moves.length > 0) {
      Object.assign(result, await learnMoves(ctx, moves, now));
    }
    return { ...result, liveActivities: await hasLiveActivities(ctx, now) };
  },
});

async function learnMoves(ctx: MutationCtx, moves: Move[], now: number) {
  const [stops, progressRows, buckets] = await Promise.all([
    ctx.db.query("stops").collect(),
    ctx.db.query("etaProgress").collect(),
    cityBuckets(ctx, now),
  ]);
  const stopsById = new Map(stops.map((s) => [s.stopId, s]));
  const progressByLabel = new Map(progressRows.map((p) => [p.label, p]));

  const models = new Map<string, Promise<TripModel | null>>();
  const tripModel = (tripId: string) => {
    let model = models.get(tripId);
    if (!model) {
      model = (async () => {
        const trip = await ctx.db
          .query("trips")
          .withIndex("by_trip_id", (q) => q.eq("tripId", tripId))
          .first();
        const route =
          trip &&
          (await ctx.db
            .query("routes")
            .withIndex("by_route_id", (q) => q.eq("routeId", trip.routeId))
            .first());
        const bucket = route ? buckets.get(route.agencyId) : undefined;
        if (!trip || !route || bucket === undefined) return null;
        const chain = buildChain(await orderedStops(ctx, tripId, stopsById));
        if (chain.stops.length < 2) return null;
        return { routeId: route.routeId, shapeId: trip.shapeId, bucket, chain };
      })();
      models.set(tripId, model);
    }
    return model;
  };

  const store = segmentStore(ctx, now);
  let samples = 0;
  let resolved = 0;

  for (const move of moves) {
    const model = await tripModel(move.tripId);
    if (!model) continue;
    const { chain } = model;
    const stored = progressByLabel.get(move.label);
    const state =
      stored?.tripId === move.tripId
        ? {
            passedIdx: stored.passedIdx,
            passedAt: stored.passedAt,
            prediction: stored.prediction,
          }
        : { passedIdx: undefined, passedAt: undefined, prediction: undefined };

    const from = project(chain, move.from.lat, move.from.lon, state.passedIdx);
    const to = from && project(chain, move.to.lat, move.to.lon, from.segIdx);
    if (!from || !to || from.offKm > OFF_ROUTE_KM || to.offKm > OFF_ROUTE_KM) {
      continue;
    }

    for (const pass of stopPasses(
      chain,
      { progressKm: from.progressKm, at: move.from.at },
      { progressKm: to.progressKm, at: move.to.at },
    )) {
      // GPS jitter crossing a stop backwards and forwards again
      if (state.passedIdx !== undefined && pass.stopIdx <= state.passedIdx) {
        continue;
      }
      if (state.passedIdx !== undefined && state.passedAt !== undefined) {
        for (const sample of segmentSamples(
          chain,
          state.passedIdx,
          state.passedAt,
          pass.stopIdx,
          pass.at,
        )) {
          await store.record(model, sample);
          samples++;
        }
      }
      const prediction = state.prediction;
      if (prediction?.stopIdx === pass.stopIdx) {
        await ctx.db.insert("etaErrors", {
          source: prediction.source,
          horizonSeconds: (prediction.arrivesAt - prediction.madeAt) / 1000,
          errorSeconds: (pass.at - prediction.arrivesAt) / 1000,
          at: now,
        });
        state.prediction = undefined;
        resolved++;
      }
      state.passedIdx = pass.stopIdx;
      state.passedAt = pass.at;
    }

    if (
      state.prediction &&
      state.passedIdx !== undefined &&
      state.prediction.stopIdx <= state.passedIdx
    ) {
      state.prediction = undefined;
    }
    if (!state.prediction && Math.random() < PREDICTION_RATE) {
      const targetIdx =
        to.segIdx + 1 + Math.floor(Math.random() * PREDICTION_MAX_STOPS_AHEAD);
      if (targetIdx < chain.stops.length) {
        const eta = predictSeconds(
          chain,
          to,
          targetIdx,
          await store.lookup(model),
        );
        state.prediction = {
          stopIdx: targetIdx,
          madeAt: move.to.at,
          arrivesAt: move.to.at + eta.seconds * 1000,
          source: eta.source,
        };
      }
    }

    await saveProgress(ctx, stored, { ...move, ...state }, now);
  }

  return { samples, resolved, segmentsWritten: await store.flush() };
}

type ProgressState = Pick<
  Doc<"etaProgress">,
  "label" | "tripId" | "passedIdx" | "passedAt" | "prediction"
>;

// written only when a stop was passed or a prediction changed, not per fix
async function saveProgress(
  ctx: MutationCtx,
  stored: Doc<"etaProgress"> | undefined,
  { label, tripId, passedIdx, passedAt, prediction }: ProgressState,
  now: number,
) {
  const next = {
    label,
    tripId,
    passedIdx,
    passedAt,
    prediction,
    updatedAt: now,
  };
  if (!stored) {
    if (passedIdx !== undefined || prediction) {
      await ctx.db.insert("etaProgress", next);
    }
    return;
  }
  const unchanged =
    stored.tripId === tripId &&
    stored.passedIdx === passedIdx &&
    stored.passedAt === passedAt &&
    stored.prediction?.stopIdx === prediction?.stopIdx &&
    stored.prediction?.madeAt === prediction?.madeAt;
  if (!unchanged) await ctx.db.replace(stored._id, next);
}

const HORIZONS = [
  { label: "0-5 min", maxSeconds: 5 * 60 },
  { label: "5-10 min", maxSeconds: 10 * 60 },
  { label: "10-20 min", maxSeconds: 20 * 60 },
  { label: "20+ min", maxSeconds: Infinity },
];

// How far predictions were from the observed pass, by model and horizon.
// `errorSeconds` > 0 means the bus came later than predicted.
export const etaAccuracy = internalQuery({
  args: { hours: v.optional(v.number()) },
  handler: async (ctx, { hours = 24 }) => {
    const errors = await ctx.db
      .query("etaErrors")
      .withIndex("by_at", (q) => q.gte("at", Date.now() - hours * 3600_000))
      .take(20_000);
    return summarizeErrors(errors);
  },
});

export function summarizeErrors(
  errors: Pick<
    Doc<"etaErrors">,
    "source" | "horizonSeconds" | "errorSeconds"
  >[],
) {
  const groups = new Map<string, number[]>();
  for (const e of errors) {
    const horizon = HORIZONS.find((h) => e.horizonSeconds < h.maxSeconds);
    const key = `${e.source}|${horizon?.label}`;
    groups.set(key, [...(groups.get(key) ?? []), e.errorSeconds]);
  }
  return [...groups.entries()]
    .map(([key, signed]) => {
      const [source, horizon] = key.split("|");
      const abs = signed.map(Math.abs).sort((a, b) => a - b);
      const mean = (xs: number[]) => xs.reduce((a, b) => a + b, 0) / xs.length;
      return {
        source,
        horizon,
        samples: signed.length,
        maeSeconds: Math.round(mean(abs)),
        p80Seconds: Math.round(abs[Math.ceil(abs.length * 0.8) - 1]),
        biasSeconds: Math.round(mean(signed)),
      };
    })
    .sort(
      (a, b) =>
        a.source.localeCompare(b.source) ||
        HORIZONS.findIndex((h) => h.label === a.horizon) -
          HORIZONS.findIndex((h) => h.label === b.horizon),
    );
}

// What the model has learned so far: segments with any samples, and those
// with enough to be used.
export const learnedSegments = internalQuery({
  args: {},
  handler: async (ctx) => {
    const rows = await ctx.db.query("segmentStats").take(20_000);
    const allHours = rows.filter((r) => r.bucket === ALL_HOURS);
    const hourly = rows.filter((r) => r.bucket !== ALL_HOURS);
    const usable = (xs: typeof rows) =>
      xs.filter((r) => r.samples >= MIN_SAMPLES).length;
    return {
      segments: allHours.length,
      usableSegments: usable(allHours),
      hourlyRows: hourly.length,
      usableHourlyRows: usable(hourly),
      samples: allHours.reduce((n, r) => n + r.samples, 0),
      vehiclesTracked: (await ctx.db.query("etaProgress").collect()).length,
    };
  },
});

export const cleanup = internalMutation({
  args: {},
  handler: async (ctx) => {
    const now = Date.now();
    const stale = await Promise.all([
      ctx.db
        .query("etaErrors")
        .withIndex("by_at", (q) => q.lt("at", now - KEEP_ERRORS_MS))
        .take(CLEANUP_BATCH),
      ctx.db
        .query("etaProgress")
        .withIndex("by_updated", (q) =>
          q.lt("updatedAt", now - KEEP_PROGRESS_MS),
        )
        .take(CLEANUP_BATCH),
      ctx.db
        .query("segmentStats")
        .withIndex("by_updated", (q) =>
          q.lt("updatedAt", now - KEEP_SEGMENTS_MS),
        )
        .take(CLEANUP_BATCH),
    ]);
    for (const doc of stale.flat()) await ctx.db.delete(doc._id);
    if (stale.some((batch) => batch.length === CLEANUP_BATCH)) {
      await ctx.scheduler.runAfter(0, internal.etaLearning.cleanup, {});
    }
    return stale.flat().length;
  },
});
