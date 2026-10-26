import { v } from "convex/values";
import type { Doc } from "./_generated/dataModel";
import {
  internalMutation,
  internalQuery,
  type MutationCtx,
} from "./_generated/server";
import { mirrorRows } from "./sync";
import { shapePointValidator } from "./validators/shape";

// One shape per mutation, read and written whole: 5k existing + 5k incoming
// stays far inside the per-transaction limits. The largest shape is ~1.3k.
export const MAX_SHAPE_POINTS = 5000;

// Destructive changes need two consecutive runs proposing the identical
// change: a shape absent twice is removed, a shape shrinking below this ratio
// of its stored points is replaced only when the same geometry comes back.
const SHRINK_RATIO = 0.7;

type Pending = NonNullable<Doc<"shapeCatalog">["pending"]>;

// A pending change is confirmable only by the very next run: if any run
// started after the one that proposed it (an empty or failed feed included),
// syncHealth's last attempt is newer than the proposal and it starts over.
async function proposedByLastRun(ctx: MutationCtx, pending: Pending) {
  const health = await ctx.db
    .query("syncHealth")
    .withIndex("by_job", (q) => q.eq("job", "sync-shapes"))
    .unique();
  return pending.observedAt >= (health?.lastAttemptStartedAt ?? 0);
}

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
// geometry, so a held shrink is applied only if the next run brings the same.
// A run older than the shape's last sync (an overlapping manual run) writes
// nothing.
export const syncShape = internalMutation({
  args: {
    shapeId: v.string(),
    points: v.array(shapePointValidator),
    fingerprint: v.string(),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { shapeId, points, fingerprint, runStartedAt }) => {
    const entry = await catalogRow(ctx, shapeId);
    if (entry && entry.syncedAt > runStartedAt) {
      return { inserted: 0, updated: 0, deleted: 0, held: false };
    }
    const existing = await storedPoints(ctx, shapeId);

    const shrinks = points.length < existing.length * SHRINK_RATIO;
    const confirmed =
      entry?.pending?.kind === "shrink" &&
      entry.pending.fingerprint === fingerprint &&
      (await proposedByLastRun(ctx, entry.pending));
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

// A catalog shape missing from the feed is marked on its first absence and
// deleted, points and catalog row together, on the very next. A run older than the
// shape's last sync is fenced off. Shapes without a catalog row (stored before
// the catalog existed) are deleted outright: only the one-off cleanup calls
// this for them.
export const removeShape = internalMutation({
  args: { shapeId: v.string(), runStartedAt: v.number() },
  handler: async (ctx, { shapeId, runStartedAt }) => {
    const entry = await catalogRow(ctx, shapeId);
    if (entry) {
      if (entry.syncedAt >= runStartedAt) return { deleted: 0, held: false };
      const confirmed =
        entry.pending?.kind === "remove" &&
        (await proposedByLastRun(ctx, entry.pending));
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
    }

    const points = await storedPoints(ctx, shapeId);
    for (const point of points) await ctx.db.delete(point._id);
    if (entry) await ctx.db.delete(entry._id);
    return { deleted: points.length, held: false };
  },
});
