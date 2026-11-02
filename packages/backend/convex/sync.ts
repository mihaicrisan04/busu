import type { WithoutSystemFields } from "convex/server";
import type { Doc, Id, TableNames } from "./_generated/dataModel";
import type { MutationCtx } from "./_generated/server";
import { currentRun, patchHealth, proposedByPreviousRun } from "./syncHealth";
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

export function hasChanges(doc: object, row: object) {
  const current = doc as Record<string, unknown>;
  return Object.entries(row).some(
    ([k, value]) => !sameValue(current[k], value),
  );
}

// arrays (scraped departure lists) compare by content
function sameValue(a: unknown, b: unknown) {
  return (
    a === b ||
    (Array.isArray(a) &&
      Array.isArray(b) &&
      a.length === b.length &&
      a.every((item, i) => item === b[i]))
  );
}

// A snapshot run deleting more than this share of stored rows is held whole
// (no inserts, updates or deletes) until the next run proposes the identical
// change. Holding all of it keeps two timetables from mixing.
const MAX_UNCONFIRMED_DELETE_RATIO = 0.2;

// Like mirrorRows, but a large delete needs confirmation: the first run
// records its fingerprint in `syncHealth.pendingDestructive` and returns a
// `held` reason instead of writing; the very next run with the same
// fingerprint applies, a different one replaces it, and a normal run clears
// it. Aborts if a newer run of `job` has started.
export async function mirrorSnapshot<T extends TableNames>(
  ctx: MutationCtx,
  job: SyncJob,
  runStartedAt: number,
  table: T,
  existing: Doc<T>[],
  rows: Row<T>[],
  key: (row: Row<T> | Doc<T>) => string | number,
) {
  const incoming = new Set(rows.map(key));
  const deleted = existing.map(key).filter((k) => !incoming.has(k));
  const health = await currentRun(ctx, job, runStartedAt);

  if (deleted.length > existing.length * MAX_UNCONFIRMED_DELETE_RATIO) {
    const fingerprint = hash(
      [rows.length, ...deleted.map(String).sort()].join("\n"),
    );
    const pending = health?.pendingDestructive;
    const confirmed =
      pending?.fingerprint === fingerprint &&
      proposedByPreviousRun(health, pending.observedAt);
    if (!confirmed) {
      await patchHealth(ctx, job, {
        pendingDestructive: { fingerprint, observedAt: runStartedAt },
      });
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
