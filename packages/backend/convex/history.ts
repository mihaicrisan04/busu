import { v } from "convex/values";
import { internalQuery } from "./_generated/server";

// The tables packages/history copies to its DuckDB store on mihais-box
// (BUSU-121). It pulls with the admin key; nothing here is public.
const historyTableValidator = v.union(
  v.literal("tripRuns"),
  v.literal("etaErrors"),
  v.literal("etaAccuracyDaily"),
);

export const MAX_PAGE = 4000;

// Rows created in [from, to), oldest first. Both ends bound the index range,
// so a page costs its window, never the whole table.
export const page = internalQuery({
  args: {
    table: historyTableValidator,
    from: v.number(),
    to: v.number(),
    limit: v.number(),
  },
  handler: async (ctx, { table, from, to, limit }) =>
    await ctx.db
      .query(table)
      .withIndex("by_creation_time", (q) =>
        q.gte("_creationTime", from).lt("_creationTime", to),
      )
      .take(Math.min(limit, MAX_PAGE)),
});
