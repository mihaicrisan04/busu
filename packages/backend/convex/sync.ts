import type { WithoutSystemFields } from "convex/server";
import type { Doc, Id, TableNames } from "./_generated/dataModel";
import type { MutationCtx } from "./_generated/server";

type Row<T extends TableNames> = WithoutSystemFields<Doc<T>>;

// Makes `existing` mirror `rows`: insert new keys, patch only rows that actually
// changed (every write re-runs all subscribers), delete keys no longer present.
// An empty feed is an upstream glitch, never "delete everything".
export async function mirrorRows<T extends TableNames>(
  ctx: MutationCtx,
  table: T,
  existing: Doc<T>[],
  rows: Row<T>[],
  key: (row: Row<T> | Doc<T>) => unknown,
) {
  const counts = { inserted: 0, updated: 0, deleted: 0 };
  if (rows.length === 0) return counts;

  const byKey = new Map(existing.map((doc) => [key(doc), doc]));
  const kept = new Set<Id<T>>();

  for (const row of new Map(rows.map((r) => [key(r), r])).values()) {
    const doc = byKey.get(key(row));
    if (!doc) {
      await ctx.db.insert(table, row);
      counts.inserted++;
      continue;
    }
    kept.add(doc._id);
    if (hasChanges(doc, row)) {
      await ctx.db.patch(doc._id, row as Partial<Doc<T>>);
      counts.updated++;
    }
  }

  for (const doc of existing) {
    if (!kept.has(doc._id)) {
      await ctx.db.delete(doc._id);
      counts.deleted++;
    }
  }
  return counts;
}

function hasChanges(doc: object, row: object) {
  const current = doc as Record<string, unknown>;
  return Object.entries(row).some(([k, value]) => current[k] !== value);
}
