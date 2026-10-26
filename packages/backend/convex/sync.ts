import type { WithoutSystemFields } from "convex/server";
import type { Doc, Id, TableNames } from "./_generated/dataModel";
import type { MutationCtx } from "./_generated/server";
import type { SyncJob } from "./syncSchedules";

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

// A snapshot run deleting more than this share of stored rows is held whole
// (no inserts, updates or deletes) until the next run proposes the identical
// change. Holding all of it keeps two timetables from mixing.
const MAX_UNCONFIRMED_DELETE_RATIO = 0.2;

// Like mirrorRows, but a large delete needs confirmation: the first run
// records its fingerprint in `syncHealth.pendingDestructive` and returns a
// `held` reason instead of writing; the next run with the same fingerprint
// applies, a different one replaces it, and a normal run clears it.
export async function mirrorSnapshot<T extends TableNames>(
  ctx: MutationCtx,
  job: SyncJob,
  table: T,
  existing: Doc<T>[],
  rows: Row<T>[],
  key: (row: Row<T> | Doc<T>) => string | number,
) {
  const incoming = new Set(rows.map(key));
  const deleted = existing.map(key).filter((k) => !incoming.has(k));
  const health = await ctx.db
    .query("syncHealth")
    .withIndex("by_job", (q) => q.eq("job", job))
    .unique();

  if (deleted.length > existing.length * MAX_UNCONFIRMED_DELETE_RATIO) {
    const fingerprint = hash(
      [rows.length, ...deleted.map(String).sort()].join("\n"),
    );
    // only the very next run confirms: any run started since the proposal
    // (an empty or failed one included) means it starts over
    const pending = health?.pendingDestructive;
    const confirmed =
      pending?.fingerprint === fingerprint &&
      pending.observedAt >= (health?.lastAttemptStartedAt ?? 0);
    if (!confirmed) {
      const pendingDestructive = { fingerprint, observedAt: Date.now() };
      if (health) await ctx.db.patch(health._id, { pendingDestructive });
      else {
        await ctx.db.insert("syncHealth", {
          job,
          lastAttemptStartedAt: 0,
          lastOutcome: "degraded",
          consecutiveFailures: 0,
          pendingDestructive,
        });
      }
      return {
        inserted: 0,
        updated: 0,
        deleted: 0,
        held: `would delete ${deleted.length} of ${existing.length} rows; held until the next run confirms`,
      };
    }
  }

  if (health?.pendingDestructive) {
    await ctx.db.patch(health._id, { pendingDestructive: undefined });
  }
  return {
    ...(await mirrorRows(ctx, table, existing, rows, key)),
    held: null,
  };
}

// cyrb53: a fast 53-bit string hash, plenty to tell two snapshots apart
function hash(text: string): string {
  let h1 = 0xdeadbeef;
  let h2 = 0x41c6ce57;
  for (let i = 0; i < text.length; i++) {
    const ch = text.charCodeAt(i);
    h1 = Math.imul(h1 ^ ch, 2654435761);
    h2 = Math.imul(h2 ^ ch, 1597334677);
  }
  h1 = Math.imul(h1 ^ (h1 >>> 16), 2246822507);
  h1 ^= Math.imul(h2 ^ (h2 >>> 13), 3266489909);
  h2 = Math.imul(h2 ^ (h2 >>> 16), 2246822507);
  h2 ^= Math.imul(h1 ^ (h1 >>> 13), 3266489909);
  return (4294967296 * (2097151 & h2) + (h1 >>> 0)).toString(36);
}
