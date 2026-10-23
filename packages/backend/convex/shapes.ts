import { v } from "convex/values";
import type { Doc } from "./_generated/dataModel";
import { internalMutation } from "./_generated/server";
import { mirrorRows } from "./sync";
import { shapeApiValidator } from "./validators/shape";

// Self-hosted prod timed out ("too many system operations") deleting ~2k points
// in one mutation, so keep each call small.
const PRUNE_BATCH = 500;

// Each shape in `shapes` must be complete: its stored points are mirrored to
// exactly these, so a shortened shape loses its old tail.
export const updateShapes = internalMutation({
  args: {
    shapes: v.array(shapeApiValidator),
  },
  handler: async (ctx, { shapes }) => {
    const counts = { inserted: 0, updated: 0, deleted: 0 };
    for (const shapeId of new Set(shapes.map((p) => p.shape_id))) {
      const existing = await ctx.db
        .query("shapes")
        .withIndex("by_shape_sequence", (q) => q.eq("shapeId", shapeId))
        .collect();
      const result = await mirrorRows(
        ctx,
        "shapes",
        existing,
        shapes
          .filter((p) => p.shape_id === shapeId)
          .map((p) => ({
            shapeId,
            shapePtLat: p.shape_pt_lat,
            shapePtLon: p.shape_pt_lon,
            shapePtSequence: p.shape_pt_sequence,
            shapeDistTraveled: p.shape_dist_traveled ?? undefined,
          })),
        (row) => row.shapePtSequence,
      );
      counts.inserted += result.inserted;
      counts.updated += result.updated;
      counts.deleted += result.deleted;
    }
    return counts;
  },
});

// Deletes points of shapes missing from the feed. Walks distinct shapeIds via
// the index (one read per shape, not per point); call until `done`.
export const pruneShapes = internalMutation({
  args: {
    shapeIds: v.array(v.string()),
  },
  handler: async (ctx, { shapeIds }) => {
    const keep = new Set(shapeIds);
    let deleted = 0;
    let lastShapeId: string | null = null;

    while (deleted < PRUNE_BATCH) {
      const after: string | null = lastShapeId;
      const next: Doc<"shapes"> | null = await ctx.db
        .query("shapes")
        .withIndex("by_shape_sequence", (q) =>
          after === null ? q : q.gt("shapeId", after),
        )
        .first();
      if (!next) return { deleted, done: true };
      lastShapeId = next.shapeId;
      if (keep.has(next.shapeId)) continue;

      const points = await ctx.db
        .query("shapes")
        .withIndex("by_shape_sequence", (q) => q.eq("shapeId", next.shapeId))
        .take(PRUNE_BATCH - deleted);
      for (const point of points) await ctx.db.delete(point._id);
      deleted += points.length;
    }
    return { deleted, done: false };
  },
});
