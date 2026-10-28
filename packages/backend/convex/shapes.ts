import { v } from "convex/values";
import type { Doc } from "./_generated/dataModel";
import {
  internalMutation,
  internalQuery,
  type MutationCtx,
} from "./_generated/server";
import { mirrorRows } from "./sync";
import { currentRun, proposedByPreviousRun } from "./syncHealth";
import { shapePointValidator } from "./validators/shape";

// One shape per mutation, read and written whole: 5k existing + 5k incoming
// stays far inside the per-transaction limits. The largest shape is ~1.3k.
export const MAX_SHAPE_POINTS = 5000;

// Destructive changes need two consecutive runs proposing the identical
// change: a shape absent twice is removed, a shape shrinking below this ratio
// of its stored points is replaced only when the same geometry comes back.
const SHRINK_RATIO = 0.7;

// Every shape the sync has stored, with any destructive change awaiting
// confirmation. Prune reads this instead of scanning `shapes`, which costs the
// whole table on the self-hosted backend.
export const catalog = internalQuery({
  args: {},
  handler: async (ctx): Promise<Doc<"shapeCatalog">[]> =>
    ctx.db.query("shapeCatalog").collect(),
});

export const tripShapeIds = internalQuery({
  args: {},
  handler: async (ctx): Promise<string[]> => [
    ...new Set((await ctx.db.query("trips").collect()).map((t) => t.shapeId)),
  ],
});

const catalogRow = (ctx: MutationCtx, shapeId: string) =>
  ctx.db
    .query("shapeCatalog")
    .withIndex("by_shape_id", (q) => q.eq("shapeId", shapeId))
    .unique();

const storedPoints = (ctx: MutationCtx, shapeId: string) =>
  ctx.db
    .query("shapes")
    .withIndex("by_shape_sequence", (q) => q.eq("shapeId", shapeId))
    .collect();

async function upsertCatalog(
  ctx: MutationCtx,
  existing: Doc<"shapeCatalog"> | null,
  fields: Omit<Doc<"shapeCatalog">, "_id" | "_creationTime">,
) {
  if (existing) await ctx.db.patch(existing._id, fields);
  else await ctx.db.insert("shapeCatalog", fields);
}

// Mirrors one complete shape from the feed. `fingerprint` hashes its canonical
// geometry, so a held shrink is applied only if the very next run brings the
// same. Aborts if a newer sync-shapes run has started.
export const syncShape = internalMutation({
  args: {
    shapeId: v.string(),
    points: v.array(shapePointValidator),
    fingerprint: v.string(),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { shapeId, points, fingerprint, runStartedAt }) => {
    const health = await currentRun(ctx, "sync-shapes", runStartedAt);
    const entry = await catalogRow(ctx, shapeId);
    const existing = await storedPoints(ctx, shapeId);

    const shrinks = points.length < existing.length * SHRINK_RATIO;
    const confirmed =
      entry?.pending?.kind === "shrink" &&
      entry.pending.fingerprint === fingerprint &&
      proposedByPreviousRun(health, entry.pending.observedAt);
    if (shrinks && !confirmed) {
      await upsertCatalog(ctx, entry, {
        shapeId,
        syncedAt: runStartedAt,
        pending: { kind: "shrink", fingerprint, observedAt: runStartedAt },
      });
      return { inserted: 0, updated: 0, deleted: 0, held: true };
    }

    const counts = await mirrorRows(
      ctx,
      "shapes",
      existing,
      points.map((point) => ({ shapeId, ...point })),
      (row) => row.shapePtSequence,
    );
    await upsertCatalog(ctx, entry, {
      shapeId,
      syncedAt: runStartedAt,
      pending: undefined,
    });
    return { ...counts, held: false };
  },
});

async function deleteShape(ctx: MutationCtx, shapeId: string) {
  const points = await storedPoints(ctx, shapeId);
  for (const point of points) await ctx.db.delete(point._id);
  return points.length;
}

// A catalog shape missing from the feed is marked on its first absence and
// deleted, points and catalog row together, on the very next run. Aborts if a
// newer sync-shapes run has started.
export const removeShape = internalMutation({
  args: { shapeId: v.string(), runStartedAt: v.number() },
  handler: async (ctx, { shapeId, runStartedAt }) => {
    const health = await currentRun(ctx, "sync-shapes", runStartedAt);
    const entry = await catalogRow(ctx, shapeId);
    if (!entry) return { deleted: 0, held: false };

    const confirmed =
      entry.pending?.kind === "remove" &&
      proposedByPreviousRun(health, entry.pending.observedAt);
    if (!confirmed) {
      await ctx.db.patch(entry._id, {
        pending: {
          kind: "remove",
          fingerprint: "absent",
          observedAt: runStartedAt,
        },
      });
      return { deleted: 0, held: true };
    }
    const deleted = await deleteShape(ctx, shapeId);
    await ctx.db.delete(entry._id);
    return { deleted, held: false };
  },
});

// One-off cleanup of shapes stored before the catalog existed, by explicit ID.
// Refuses any shape the sync tracks.
export const removeLegacyShape = internalMutation({
  args: { shapeId: v.string() },
  handler: async (ctx, { shapeId }) => {
    if (await catalogRow(ctx, shapeId)) {
      throw new Error(`${shapeId} is in the catalog; the sync owns it`);
    }
    return { deleted: await deleteShape(ctx, shapeId) };
  },
});
