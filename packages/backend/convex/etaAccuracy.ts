import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc } from "./_generated/dataModel";
import {
  internalAction,
  internalMutation,
  internalQuery,
} from "./_generated/server";
import { addDays, cityTime, dayKind } from "./calendar";
import { KEEP_ERRORS_DAYS, summarizeErrors } from "./etaLearning";
import { etaSourceValidator } from "./etaModel";

const PAGE = 4000;
// predictions further out are too few to trend
const MAX_HORIZON_SECONDS = 20 * 60;

const dayRowValidator = v.object({
  source: etaSourceValidator,
  horizon: v.string(),
  samples: v.number(),
  maeSeconds: v.number(),
  p80Seconds: v.number(),
  biasSeconds: v.number(),
});

type DayError = Pick<
  Doc<"etaErrors">,
  "source" | "horizonSeconds" | "errorSeconds"
>;

export const errorsPage = internalQuery({
  args: { serviceDate: v.string(), cursor: v.union(v.string(), v.null()) },
  handler: async (ctx, { serviceDate, cursor }) => {
    const page = await ctx.db
      .query("etaErrors")
      .withIndex("by_date", (q) => q.eq("serviceDate", serviceDate))
      .paginate({ cursor, numItems: PAGE });
    return {
      errors: page.page.map(
        ({ source, horizonSeconds, errorSeconds }): DayError => ({
          source,
          horizonSeconds,
          errorSeconds,
        }),
      ),
      continueCursor: page.continueCursor,
      isDone: page.isDone,
    };
  },
});

export const replaceDay = internalMutation({
  args: { serviceDate: v.string(), rows: v.array(dayRowValidator) },
  handler: async (ctx, { serviceDate, rows }) => {
    const old = await ctx.db
      .query("etaAccuracyDaily")
      .withIndex("by_date", (q) => q.eq("serviceDate", serviceDate))
      .collect();
    for (const row of old) await ctx.db.delete(row._id);
    const kind = dayKind(serviceDate);
    for (const row of rows) {
      await ctx.db.insert("etaAccuracyDaily", {
        serviceDate,
        dayKind: kind,
        ...row,
      });
    }
  },
});

// Rolls a service day's prediction errors (yesterday's by default) into
// etaAccuracyDaily, replacing whatever that day had. Only days whose errors
// are all still kept, and never with nothing: a rerun can't erase history.
export const rollupDay = internalAction({
  args: { serviceDate: v.optional(v.string()) },
  handler: async (ctx, args) => {
    const today = cityTime(Date.now()).date;
    const serviceDate = args.serviceDate ?? addDays(today, -1);
    const oldest = addDays(today, 1 - KEEP_ERRORS_DAYS);
    if (serviceDate < oldest) {
      throw new Error(
        `ETA accuracy rollup: ${serviceDate} is past the ${KEEP_ERRORS_DAYS} days of kept errors (oldest ${oldest})`,
      );
    }
    const errors: DayError[] = [];
    let cursor: string | null = null;
    for (;;) {
      const page: {
        errors: DayError[];
        continueCursor: string;
        isDone: boolean;
      } = await ctx.runQuery(internal.etaAccuracy.errorsPage, {
        serviceDate,
        cursor,
      });
      errors.push(
        ...page.errors.filter((e) => e.horizonSeconds < MAX_HORIZON_SECONDS),
      );
      if (page.isDone) break;
      cursor = page.continueCursor;
    }
    if (errors.length === 0) {
      console.log("ETA accuracy rollup: no errors, kept as is", {
        serviceDate,
      });
      return { serviceDate, rows: [] };
    }
    const rows = summarizeErrors(errors);
    await ctx.runMutation(internal.etaAccuracy.replaceDay, {
      serviceDate,
      rows,
    });
    console.log("ETA accuracy rollup:", { serviceDate, errors: errors.length });
    return { serviceDate, rows };
  },
});

// The daily accuracy of the last `days` service days, oldest first.
export const accuracyTrend = internalQuery({
  args: { days: v.optional(v.number()) },
  handler: async (ctx, { days = 28 }) => {
    const from = addDays(cityTime(Date.now()).date, -days);
    const rows = await ctx.db
      .query("etaAccuracyDaily")
      .withIndex("by_date", (q) => q.gte("serviceDate", from))
      .collect();
    return rows.map(({ _id, _creationTime, ...row }) => row);
  },
});
