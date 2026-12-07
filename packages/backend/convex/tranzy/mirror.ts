import type { WithoutSystemFields } from "convex/server";
import { type Validator, v } from "convex/values";
import type { Doc } from "../_generated/dataModel";
import { type ActionCtx, internalMutation } from "../_generated/server";
import schema from "../schema";
import { mirrorSnapshot } from "../sync";
import { type SyncResult, syncJob } from "../syncJob";
import type { SyncJob } from "../syncSchedules";
import { type FeedRow, mapFeed, tranzyFetch } from "./lib";

// The Tranzy tables mirrored whole from each feed snapshot
type MirroredTable = "agencies" | "routes" | "stops" | "stopTimes" | "trips";
type Row<T extends MirroredTable> = WithoutSystemFields<Doc<T>>;

export type Mirror<T extends MirroredTable> = {
  job: SyncJob;
  table: T;
  key: (row: Row<T> | Doc<T>) => string | number;
};

// a held snapshot says why; the run is then degraded
export type Written = { held: string | null };

// Writes one snapshot of `table`, validated as stored rows. A field the feed
// left out is written as absent, so a value Tranzy dropped is removed.
export function mirrorMutation<T extends MirroredTable>({
  job,
  table,
  key,
}: Mirror<T>) {
  const { validator } = schema.tables[table];
  const fields = Object.keys(validator.fields);
  return internalMutation({
    args: {
      rows: v.array(validator as unknown as Validator<Row<T>>),
      runStartedAt: v.number(),
    },
    handler: async (ctx, args) => {
      const rows = args.rows.map(
        (row) =>
          Object.fromEntries(
            fields.map((f) => [f, (row as Record<string, unknown>)[f]]),
          ) as Row<T>,
      );
      const counts = await mirrorSnapshot(
        ctx,
        job,
        args.runStartedAt,
        table,
        await ctx.db.query(table).collect(),
        rows,
        key,
      );
      console.log(`${table} sync:`, counts);
      return counts;
    },
  });
}

// Fetches `endpoint`, reads each row into its stored shape (a repeated key
// fails the run) and hands the snapshot to `write`. An empty feed or a
// snapshot held for confirmation is a degraded run.
export function mirrorJob<T extends MirroredTable>(
  { job, key }: Mirror<T>,
  {
    endpoint,
    fetch,
    read,
    write,
  }: {
    endpoint: string;
    fetch: { deadlineMs: number; retries: number; requiresAgency?: boolean };
    read: (row: FeedRow) => Row<T>;
    write: (
      ctx: ActionCtx,
      args: { rows: Row<T>[]; runStartedAt: number },
    ) => Promise<Written>;
  },
) {
  return syncJob(job, async (ctx, { startedAt }): Promise<SyncResult> => {
    const rows = mapFeed(
      endpoint,
      await tranzyFetch({ ctx, endpoint, ...fetch }),
      read,
      key,
    );
    if (rows.length === 0) return { outcome: "degraded", reason: "empty feed" };
    const { held } = await write(ctx, { rows, runStartedAt: startedAt });
    if (held) return { outcome: "degraded", reason: held };
    return { outcome: "accepted", count: rows.length };
  });
}
