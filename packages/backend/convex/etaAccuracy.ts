import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc } from "./_generated/dataModel";
import {
  internalAction,
  internalMutation,
  internalQuery,
} from "./_generated/server";
import { addDays, cityTime, dayKind } from "./calendar";
import { KEEP_ERRORS_DAYS } from "./etaLearning";
import { type EtaSource, etaSourceValidator } from "./etaModel";
import { forEachPage, type Page } from "./pages";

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
    await forEachPage(
      (cursor): Promise<Page & { errors: DayError[] }> =>
        ctx.runQuery(internal.etaAccuracy.errorsPage, { serviceDate, cursor }),
      (page) =>
        errors.push(
          ...page.errors.filter((e) => e.horizonSeconds < MAX_HORIZON_SECONDS),
        ),
    );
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

const HORIZONS = [
  { label: "0-5 min", maxSeconds: 5 * 60 },
  { label: "5-10 min", maxSeconds: 10 * 60 },
  { label: "10-20 min", maxSeconds: 20 * 60 },
  { label: "20+ min", maxSeconds: Infinity },
];

// How far predictions were from the observed pass, by model and horizon.
// `errorSeconds` > 0 means the bus came later than predicted.
export const etaAccuracy = internalQuery({
  args: { hours: v.optional(v.number()) },
  handler: async (ctx, { hours = 24 }) => {
    const errors = await ctx.db
      .query("etaErrors")
      .withIndex("by_at", (q) => q.gte("at", Date.now() - hours * 3600_000))
      .take(20_000);
    return summarizeErrors(errors);
  },
});

export function summarizeErrors(
  errors: Pick<
    Doc<"etaErrors">,
    "source" | "horizonSeconds" | "errorSeconds"
  >[],
) {
  const groups = new Map<
    string,
    { source: EtaSource; horizon: number; signed: number[] }
  >();
  for (const e of errors) {
    const horizon = HORIZONS.findIndex((h) => e.horizonSeconds < h.maxSeconds);
    const key = `${e.source}|${horizon}`;
    const group = groups.get(key) ?? { source: e.source, horizon, signed: [] };
    group.signed.push(e.errorSeconds);
    groups.set(key, group);
  }
  return [...groups.values()]
    .sort((a, b) => a.source.localeCompare(b.source) || a.horizon - b.horizon)
    .map(({ source, horizon, signed }) => {
      const abs = signed.map(Math.abs).sort((a, b) => a - b);
      const mean = (xs: number[]) => xs.reduce((a, b) => a + b, 0) / xs.length;
      return {
        source,
        horizon: HORIZONS[horizon].label,
        samples: signed.length,
        maeSeconds: Math.round(mean(abs)),
        p80Seconds: Math.round(abs[Math.ceil(abs.length * 0.8) - 1]),
        biasSeconds: Math.round(mean(signed)),
      };
    });
}
