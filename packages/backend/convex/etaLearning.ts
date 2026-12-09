import { type Infer, v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc } from "./_generated/dataModel";
import {
  internalAction,
  internalMutation,
  internalQuery,
  type MutationCtx,
} from "./_generated/server";
import { cityTime, slotOf } from "./calendar";
import {
  ALL_HOURS,
  addSample,
  currentRun,
  finish,
  follow,
  lastFixAt,
  locate,
  MIN_SAMPLES,
  OFF_ROUTE_KM,
  predictSeconds,
  RUN_GAP_MS,
  segmentSamples,
} from "./etaModel";
import {
  loadNetwork,
  type Network,
  type Segments,
  segmentKey,
  segmentLookup,
  type TripModel,
  tripModel,
  tripSegments,
} from "./network";
import { forEachPage, type Page } from "./pages";
import { addPass, type Run, saveRun } from "./tripRuns";

// a share of moving buses carries a prediction, checked when they pass the
// stop: enough for accuracy stats, few writes
const PREDICTION_RATE = 0.2;
const PREDICTION_MAX_STOPS_AHEAD = 12;
// a bus seen but not passing stops is written down this often, so a long
// layover in sight doesn't read as lost track
const FIX_REFRESH_MS = RUN_GAP_MS / 2;

const HOUR_MS = 60 * 60_000;
const DAY_MS = 24 * HOUR_MS;
// errors and runs live on in the history store (packages/history, BUSU-121):
// here they stay only as long as the backend reads them
export const KEEP_ERRORS_DAYS = 3;
const KEEP_ERRORS_MS = KEEP_ERRORS_DAYS * DAY_MS;
const KEEP_PROGRESS_MS = DAY_MS;
// segments nobody drove for this long left the network (re-routed lines)
const KEEP_SEGMENTS_MS = 60 * DAY_MS;
const KEEP_RUNS_MS = 7 * DAY_MS;
const CLEANUP_BATCH = 2000;
// a range read costs its whole range and every delete is a stored revision,
// so the cleanup takes an hour of old rows at a time and rests in between
const CLEANUP_WINDOW_MS = HOUR_MS;
const CLEANUP_PAUSE_MS = 5_000;
// how far past what's kept the nightly cleanup starts: a missed night or two
const CLEANUP_REACH_MS = 3 * DAY_MS;

const fix = v.object({ lat: v.number(), lon: v.number(), at: v.number() });

// one vehicle between two consecutive fixes on the same trip, or from the
// last fix on `tripId` to the first on its next trip (`endsTrip`)
export const moveValidator = v.object({
  label: v.string(),
  tripId: v.string(),
  from: fix,
  to: fix,
  endsTrip: v.optional(v.boolean()),
});
export type Move = Infer<typeof moveValidator>;

// Learned segment estimates of the shapes this tick touches, loaded once
// and written back only where a sample landed.
function segmentStore(ctx: MutationCtx, network: Network) {
  const touched = new Map<string, { model: TripModel; segments: Segments }>();
  return {
    async lookup(model: TripModel) {
      return segmentLookup(
        await tripSegments(ctx, model, network),
        model.bucket,
      );
    },

    async record(
      model: TripModel,
      sample: { fromStopId: number; toStopId: number; seconds: number },
    ) {
      const segments = await tripSegments(ctx, model, network);
      touched.set(model.trip.shapeId, { model, segments });
      for (const bucket of [model.bucket, ALL_HOURS]) {
        const key = segmentKey(bucket, sample.fromStopId, sample.toStopId);
        const entry = segments.get(key);
        segments.set(key, {
          bucket,
          fromStopId: sample.fromStopId,
          toStopId: sample.toStopId,
          id: entry?.id,
          estimate: addSample(entry?.estimate, sample.seconds),
          dirty: true,
        });
      }
    },

    async flush() {
      let written = 0;
      for (const { model, segments } of touched.values()) {
        for (const { id, dirty, estimate, ...segment } of segments.values()) {
          if (!dirty) continue;
          const row = { ...estimate, updatedAt: network.now };
          if (id) await ctx.db.patch(id, row);
          else {
            await ctx.db.insert("segmentStats", {
              ...segment,
              ...row,
              routeId: model.route.routeId,
              shapeId: model.trip.shapeId,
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
    const result = await learnMoves(ctx, moves, Date.now());
    console.log("ETA learning:", { moves: moves.length, ...result });
    return result;
  },
});

async function learnMoves(ctx: MutationCtx, moves: Move[], now: number) {
  const [network, progressRows] = await Promise.all([
    loadNetwork(ctx, now),
    ctx.db.query("etaProgress").collect(),
  ]);
  const progressByLabel = new Map(progressRows.map((p) => [p.label, p]));
  const store = segmentStore(ctx, network);
  let samples = 0;
  let resolved = 0;
  let progressWritten = 0;
  let outOfOrder = 0;
  let runsSaved = 0;
  const rewritten = new Set<string>();

  for (const move of moves) {
    const stored = progressByLabel.get(move.label);
    // learn jobs of consecutive syncs can run in either order
    if (stored && move.from.at < lastFixAt(stored)) {
      outOfOrder++;
      continue;
    }
    const model = await tripModel(ctx, move.tripId, network);
    if (!model) continue;
    const { chain } = model;
    let state = currentRun(stored, move.tripId, chain, move.from.at);
    const located = locate(
      chain,
      move.from.lat,
      move.from.lon,
      state.passedIdx,
      state.reached,
    );
    if (!located) continue;
    if (located.restarted) state = {};
    if (move.endsTrip && state.passedIdx === undefined) continue;
    const moved = (move.endsTrip ? finish : follow)(
      chain,
      located.position,
      move.from.at,
      state.reached,
      move.to,
    );
    if (!moved || moved.to.offKm > OFF_ROUTE_KM) continue;
    const { to } = moved;
    state.reached = moved.reached;

    for (const pass of moved.passes) {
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
        const arrival = cityTime(prediction.arrivesAt);
        await ctx.db.insert("etaErrors", {
          source: prediction.source,
          horizonSeconds: (prediction.arrivesAt - prediction.madeAt) / 1000,
          errorSeconds: (pass.at - prediction.arrivesAt) / 1000,
          at: now,
          routeId: model.route.routeId,
          stopId: chain.stops[pass.stopIdx].stopId,
          serviceDate: arrival.date,
          slot: slotOf(arrival.seconds),
        });
        state.prediction = undefined;
        resolved++;
      }
      state.passedIdx = pass.stopIdx;
      state.passedAt = pass.at;
      state.run = addPass(state.run, model, pass);
    }

    if (
      state.prediction &&
      state.passedIdx !== undefined &&
      state.prediction.stopIdx <= state.passedIdx
    ) {
      state.prediction = undefined;
    }
    if (
      !move.endsTrip &&
      !state.prediction &&
      Math.random() < PREDICTION_RATE
    ) {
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

    const next = { ...move, ...state, fixAt: move.to.at };
    if (stored?.run && stored.run.startedAt !== state.run?.startedAt) {
      if (await saveRun(ctx, network, { ...stored, run: stored.run })) {
        runsSaved++;
      }
    }
    if (await saveProgress(ctx, stored, next, now)) {
      progressWritten++;
      rewritten.add(move.label);
    }
  }

  // buses that went quiet mid-run: no later move will end their run
  for (const row of progressRows) {
    if (!row.run || rewritten.has(row.label)) continue;
    if (now - lastFixAt(row) <= RUN_GAP_MS) continue;
    if (await saveRun(ctx, network, { ...row, run: row.run })) runsSaved++;
    await ctx.db.patch(row._id, { run: undefined });
  }

  return {
    samples,
    resolved,
    segmentsWritten: await store.flush(),
    progressWritten,
    outOfOrder,
    runsSaved,
  };
}

const sameRun = (a: Run | undefined, b: Run | undefined) =>
  a?.startedAt === b?.startedAt && a?.passes.length === b?.passes.length;

type ProgressState = Pick<
  Doc<"etaProgress">,
  | "label"
  | "tripId"
  | "passedIdx"
  | "passedAt"
  | "prediction"
  | "reached"
  | "run"
> & { fixAt: number };

// written when a stop was passed, a prediction changed, a turn may have
// begun, or the bus has been in sight long enough since the last write; not
// per fix
async function saveProgress(
  ctx: MutationCtx,
  stored: Doc<"etaProgress"> | undefined,
  {
    label,
    tripId,
    passedIdx,
    passedAt,
    prediction,
    reached,
    run,
    fixAt,
  }: ProgressState,
  now: number,
) {
  // picked field by field: callers pass the whole move along with the state
  const next = {
    label,
    tripId,
    passedIdx,
    passedAt,
    prediction,
    reached,
    run,
    fixAt,
    updatedAt: now,
  };
  if (!stored) {
    if (passedIdx === undefined && !prediction) return false;
    await ctx.db.insert("etaProgress", next);
    return true;
  }
  const unchanged =
    stored.tripId === tripId &&
    stored.passedIdx === passedIdx &&
    stored.passedAt === passedAt &&
    stored.prediction?.stopIdx === prediction?.stopIdx &&
    stored.prediction?.madeAt === prediction?.madeAt &&
    stored.reached?.at === reached?.at &&
    sameRun(stored.run, run) &&
    fixAt - lastFixAt(stored) < FIX_REFRESH_MS;
  if (!unchanged) await ctx.db.replace(stored._id, next);
  return !unchanged;
}

const LEARNED_PAGE = 4000;

type Coverage = {
  segments: number;
  usableSegments: number;
  hourlyRows: number;
  usableHourlyRows: number;
  samples: number;
};

const noCoverage = (): Coverage => ({
  segments: 0,
  usableSegments: 0,
  hourlyRows: 0,
  usableHourlyRows: 0,
  samples: 0,
});

export const learnedPage = internalQuery({
  args: { cursor: v.union(v.string(), v.null()) },
  handler: async (ctx, { cursor }) => {
    const page = await ctx.db
      .query("segmentStats")
      .paginate({ cursor, numItems: LEARNED_PAGE });
    const coverage = noCoverage();
    for (const row of page.page) {
      const usable = row.samples >= MIN_SAMPLES ? 1 : 0;
      if (row.bucket === ALL_HOURS) {
        coverage.segments++;
        coverage.usableSegments += usable;
        coverage.samples += row.samples;
      } else {
        coverage.hourlyRows++;
        coverage.usableHourlyRows += usable;
      }
    }
    return {
      coverage,
      continueCursor: page.continueCursor,
      isDone: page.isDone,
    };
  },
});

export const trackedVehicles = internalQuery({
  args: {},
  handler: async (ctx) => (await ctx.db.query("etaProgress").collect()).length,
});

// What the model has learned so far: segments with any samples, and those
// with enough to be used. Counted page by page, so it never truncates.
export const learnedSegments = internalAction({
  args: {},
  handler: async (ctx): Promise<Coverage & { vehiclesTracked: number }> => {
    const total = noCoverage();
    await forEachPage(
      (cursor): Promise<Page & { coverage: Coverage }> =>
        ctx.runQuery(internal.etaLearning.learnedPage, { cursor }),
      ({ coverage }) => {
        for (const key of Object.keys(total) as (keyof Coverage)[]) {
          total[key] += coverage[key];
        }
      },
    );
    return {
      ...total,
      vehiclesTracked: await ctx.runQuery(
        internal.etaLearning.trackedVehicles,
        {},
      ),
    };
  },
});

// Deletes what each table no longer keeps, oldest first, one window per run:
// this run takes the rows `olderBy` past their keep, the next one the hour
// after them. A backlog older than the nightly reach needs one run started
// with a bigger `olderBy`.
export const cleanup = internalMutation({
  args: { now: v.optional(v.number()), olderBy: v.optional(v.number()) },
  handler: async (ctx, args) => {
    const now = args.now ?? Date.now();
    const olderBy = args.olderBy ?? CLEANUP_REACH_MS;
    const window = (keepMs: number) => {
      const keptFrom = now - keepMs;
      const from = keptFrom - olderBy;
      return { from, to: Math.min(from + CLEANUP_WINDOW_MS, keptFrom) };
    };
    const errorsIn = window(KEEP_ERRORS_MS);
    const progressIn = window(KEEP_PROGRESS_MS);
    const segmentsIn = window(KEEP_SEGMENTS_MS);
    const runsIn = window(KEEP_RUNS_MS);
    const [errors, progress, segments, runs] = await Promise.all([
      ctx.db
        .query("etaErrors")
        .withIndex("by_at", (q) =>
          q.gte("at", errorsIn.from).lt("at", errorsIn.to),
        )
        .take(CLEANUP_BATCH),
      ctx.db
        .query("etaProgress")
        .withIndex("by_updated", (q) =>
          q.gte("updatedAt", progressIn.from).lt("updatedAt", progressIn.to),
        )
        .take(CLEANUP_BATCH),
      ctx.db
        .query("segmentStats")
        .withIndex("by_updated", (q) =>
          q.gte("updatedAt", segmentsIn.from).lt("updatedAt", segmentsIn.to),
        )
        .take(CLEANUP_BATCH),
      ctx.db
        .query("tripRuns")
        .withIndex("by_creation_time", (q) =>
          q.gte("_creationTime", runsIn.from).lt("_creationTime", runsIn.to),
        )
        .take(CLEANUP_BATCH),
    ]);
    const unsaved = progress.flatMap(({ label, tripId, run }) =>
      run ? [{ label, tripId, run }] : [],
    );
    if (unsaved.length > 0) {
      const network = await loadNetwork(ctx, now);
      for (const row of unsaved) await saveRun(ctx, network, row);
    }
    const stale = [errors, progress, segments, runs];
    for (const doc of stale.flat()) await ctx.db.delete(doc._id);
    const full = stale.some((batch) => batch.length === CLEANUP_BATCH);
    const next = full ? olderBy : olderBy - CLEANUP_WINDOW_MS;
    if (next > 0) {
      await ctx.scheduler.runAfter(
        CLEANUP_PAUSE_MS,
        internal.etaLearning.cleanup,
        { now, olderBy: next },
      );
    }
    return stale.flat().length;
  },
});
