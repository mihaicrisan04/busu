import type { Doc } from "./_generated/dataModel";
import type { MutationCtx } from "./_generated/server";
import { cityTime, type DayKind, dayKind, TIMETABLE_DAY } from "./calendar";
import { type Network, type TripModel, tripModel } from "./network";
import { serviceMinutes, terminalDepartures } from "./timetable";

// fewer passes than this say too little about a run to keep
export const MIN_RUN_PASSES = 3;

export type Run = NonNullable<Doc<"etaProgress">["run"]>;

export function addPass(
  run: Run | undefined,
  model: TripModel,
  pass: { stopIdx: number; at: number },
): Run {
  const started = run ?? {
    startedAt: pass.at,
    routeId: model.route.routeId,
    shapeId: model.trip.shapeId,
    passes: [],
  };
  const t = Math.round((pass.at - started.startedAt) / 1000);
  return { ...started, passes: [...started.passes, { i: pass.stopIdx, t }] };
}

// further off its timetable than this, a run's departure is anyone's guess
const MAX_DEPARTURE_OFF_MINUTES = 15;

// The timetable departure (service minutes) a run leaving at `minutes` made:
// the nearest one, if the run left within half the headway on that side.
export function matchDeparture(
  departures: string[],
  minutes: number,
): number | undefined {
  const times = [...new Set(departures.map(serviceMinutes))].sort(
    (a, b) => a - b,
  );
  if (times.length < 2) return undefined;
  const k = times.reduce(
    (best, time, i) =>
      Math.abs(time - minutes) < Math.abs(times[best] - minutes) ? i : best,
    0,
  );
  const nearest = times[k];
  const [before, after] = [times[k - 1], times[k + 1]];
  const neighbour = minutes >= nearest ? (after ?? before) : (before ?? after);
  const off = Math.abs(minutes - nearest);
  return off <= MAX_DEPARTURE_OFF_MINUTES &&
    off <= Math.abs(neighbour - nearest) / 2
    ? nearest
    : undefined;
}

async function scheduledDeparture(
  ctx: MutationCtx,
  network: Network,
  tripId: string,
  run: Run,
  kind: DayKind,
): Promise<number | undefined> {
  if (run.passes[0]?.i !== 0) return undefined;
  const model = await tripModel(ctx, tripId, network);
  if (!model) return undefined;
  const schedule = await ctx.db
    .query("schedules")
    .withIndex("by_short_name_service", (q) =>
      q
        .eq("routeShortName", model.route.routeShortName)
        .eq("serviceDay", TIMETABLE_DAY[kind]),
    )
    .first();
  if (!schedule) return undefined;
  const terminal = terminalDepartures(
    schedule,
    model.stops[0].name,
    model.trip.directionId,
  );
  if (!terminal.matched) return undefined;
  const { seconds } = cityTime(run.startedAt);
  const departure = matchDeparture(terminal.departures, seconds / 60);
  return departure === undefined
    ? undefined
    : run.startedAt - (seconds - departure * 60) * 1000;
}

// A departure one run of the shape already claimed that day stays its own:
// on short headways two buses can leave near the same timetable time.
async function claimed(
  ctx: MutationCtx,
  shapeId: string,
  serviceDate: string,
  departure: number,
) {
  const runs = await ctx.db
    .query("tripRuns")
    .withIndex("by_shape_date", (q) =>
      q.eq("shapeId", shapeId).eq("serviceDate", serviceDate),
    )
    .collect();
  return runs.some((run) => run.scheduledDeparture === departure);
}

// Writes down a run that ended; false when it's too short to keep.
export async function saveRun(
  ctx: MutationCtx,
  network: Network,
  { label, tripId, run }: { label: string; tripId: string; run: Run },
) {
  if (run.passes.length < MIN_RUN_PASSES) return false;
  const serviceDate = cityTime(run.startedAt).date;
  const kind = dayKind(serviceDate);
  const departure = await scheduledDeparture(ctx, network, tripId, run, kind);
  await ctx.db.insert("tripRuns", {
    serviceDate,
    dayKind: kind,
    routeId: run.routeId,
    shapeId: run.shapeId,
    tripId,
    label,
    startedAt: run.startedAt,
    scheduledDeparture:
      departure !== undefined &&
      (await claimed(ctx, run.shapeId, serviceDate, departure))
        ? undefined
        : departure,
    passes: run.passes,
  });
  return true;
}
