import { v } from "convex/values";
import { internal } from "../_generated/api";
import { type ActionCtx, internalAction } from "../_generated/server";
import { MAX_SHAPE_POINTS } from "../shapes";
import { type SyncResult, type SyncRun, syncArgs, syncJob } from "../syncJob";
import {
  int,
  mapFeed,
  num,
  numOrNull,
  STATIC_FETCH,
  str,
  tranzyFetch,
} from "./lib";

type ShapePoint = {
  shape_id: string;
  shape_pt_lat: number;
  shape_pt_lon: number;
  shape_pt_sequence: number;
  shape_dist_traveled: number | null;
};

// More than this share of stored shapes changing destructively in one run is
// flagged as a mass change, though each one still needs a second identical run.
const MASS_CHANGE_RATIO = 0.25;

// A held change is confirmed by a run this much later, not by tomorrow's: a
// shape Tranzy really changed lands the same morning. Only the nightly run
// asks for one, so a feed that never settles costs one extra call a day.
const CONFIRM_AFTER_MS = 60 * 60_000;

// Returns why the feed can't be trusted, or null. Nothing is written for a
// rejected feed. Field types are already checked by mapFeed.
function feedProblem(byShape: Map<string, ShapePoint[]>): string | null {
  for (const [shapeId, points] of byShape) {
    if (!shapeId) return "a point without shape_id";
    if (points.length > MAX_SHAPE_POINTS) {
      return `${shapeId} has ${points.length} points`;
    }
    const sequences = new Set<number>();
    for (const p of points) {
      if (sequences.has(p.shape_pt_sequence)) {
        return `${shapeId} repeats sequence ${p.shape_pt_sequence}`;
      }
      sequences.add(p.shape_pt_sequence);
      if (
        !(Math.abs(p.shape_pt_lat) <= 90) ||
        !(Math.abs(p.shape_pt_lon) <= 180)
      ) {
        return `${shapeId} has an invalid coordinate`;
      }
    }
  }
  return null;
}

// SHA-256 over the points sorted by sequence, one `sequence|lat|lon|dist`
// line each, so the same geometry always hashes the same.
async function fingerprint(points: ShapePoint[]): Promise<string> {
  const canonical = points
    .map(
      (p) =>
        `${p.shape_pt_sequence}|${p.shape_pt_lat}|${p.shape_pt_lon}|${p.shape_dist_traveled ?? ""}`,
    )
    .join("\n");
  const digest = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(canonical),
  );
  return [...new Uint8Array(digest)]
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

export const fetchShapes = internalAction({
  args: { ...syncArgs, confirming: v.optional(v.boolean()) },
  handler: (ctx, { confirming = false, ...args }) =>
    syncJob("sync-shapes", (ctx, run) => syncShapes(ctx, run, confirming))(
      ctx,
      args,
    ),
});

async function syncShapes(
  ctx: ActionCtx,
  { startedAt: runStartedAt }: SyncRun,
  confirming: boolean,
): Promise<SyncResult> {
  const points = mapFeed(
    "shapes",
    await tranzyFetch({ ctx, endpoint: "shapes", ...STATIC_FETCH }),
    (p) => ({
      shape_id: str(p.shape_id, "shape_id"),
      shape_pt_lat: num(p.shape_pt_lat, "shape_pt_lat"),
      shape_pt_lon: num(p.shape_pt_lon, "shape_pt_lon"),
      shape_pt_sequence: int(p.shape_pt_sequence, "shape_pt_sequence"),
      shape_dist_traveled: numOrNull(
        p.shape_dist_traveled,
        "shape_dist_traveled",
      ),
    }),
  );
  if (points.length === 0) {
    return { outcome: "degraded", reason: "empty feed" };
  }

  const byShape = new Map<string, ShapePoint[]>();
  for (const point of points) {
    const shapePoints = byShape.get(point.shape_id);
    if (shapePoints) shapePoints.push(point);
    else byShape.set(point.shape_id, [point]);
  }
  const problem = feedProblem(byShape);
  if (problem) return { outcome: "degraded", reason: problem };

  const catalog = await ctx.runQuery(internal.shapes.catalog, {});
  const totals = { inserted: 0, updated: 0, deleted: 0, held: 0 };

  for (const [shapeId, shapePoints] of byShape) {
    shapePoints.sort((a, b) => a.shape_pt_sequence - b.shape_pt_sequence);
    const result = await ctx.runMutation(internal.shapes.syncShape, {
      shapeId,
      points: shapePoints.map((p) => ({
        shapePtSequence: p.shape_pt_sequence,
        shapePtLat: p.shape_pt_lat,
        shapePtLon: p.shape_pt_lon,
        shapeDistTraveled: p.shape_dist_traveled ?? undefined,
      })),
      fingerprint: await fingerprint(shapePoints),
      runStartedAt,
    });
    totals.inserted += result.inserted;
    totals.updated += result.updated;
    totals.deleted += result.deleted;
    if (result.held) totals.held++;
  }

  for (const { shapeId } of catalog) {
    if (byShape.has(shapeId)) continue;
    const result = await ctx.runMutation(internal.shapes.removeShape, {
      shapeId,
      runStartedAt,
    });
    totals.deleted += result.deleted;
    if (result.held) totals.held++;
  }

  const tripShapes = await ctx.runQuery(internal.shapes.tripShapeIds, {});
  const uncovered = tripShapes.filter((id) => !byShape.has(id));
  if (uncovered.length > 0) {
    console.warn(
      `${uncovered.length} trip shapes missing from the feed: ${uncovered.slice(0, 10).join(", ")}`,
    );
  }
  console.log("Shapes sync:", { shapes: byShape.size, ...totals });

  if (totals.held > 0) {
    if (!confirming) {
      await ctx.scheduler.runAfter(
        CONFIRM_AFTER_MS,
        internal.tranzy.shapes.fetchShapes,
        { scheduled: true, confirming: true },
      );
    }
    const mass = totals.held > catalog.length * MASS_CHANGE_RATIO;
    return {
      outcome: "degraded",
      reason: `${totals.held} of ${catalog.length} shapes held until the next run confirms${mass ? " (mass change)" : ""}`,
      count: points.length,
    };
  }
  return { outcome: "accepted", count: points.length };
}
