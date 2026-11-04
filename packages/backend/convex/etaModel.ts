import { type Infer, v } from "convex/values";
import type { ServiceDay } from "./ctp/lib";

// Fallback when a segment hasn't been learned yet: an average commercial
// speed, stops included. Learned segment times include dwell too, since they
// run from one stop pass to the next.
export const AVG_SPEED_KMH = 18;
export const MIN_SAMPLES = 3;
// a bus this close to the stop along the route is at it
export const AT_STOP_KM = 0.05;
// ...and no further from it than this as the crow flies
export const AT_STOP_RADIUS_KM = 0.1;
// further from its route than this, a position says nothing about progress
export const OFF_ROUTE_KM = 0.4;
// a position fitting this much better behind the run's progress is a new run
const RESTART_MARGIN_KM = 0.15;
// a run with no position learned from for this long lost track of its bus
export const RUN_GAP_MS = 10 * 60_000;
// GPS noise of a bus standing still, along the route
const JITTER_KM = AT_STOP_KM;
// legs a position fits this close to equally are the same street, both ways
const OVERLAP_KM = 0.05;
// a bus turns around within the at-stop radius of the turnaround stop, so it
// may never drive up to twice that much of the chain
const TURN_KM = 2 * AT_STOP_RADIUS_KM;

export type ChainStop = {
  stopId: number;
  name: string;
  lat: number;
  lon: number;
};

export type Chain = { stops: ChainStop[]; cumKm: number[] };

export type Projection = {
  segIdx: number;
  fraction: number;
  progressKm: number;
  offKm: number;
};

export const etaSourceValidator = v.union(
  v.literal("learned"),
  v.literal("estimate"),
);
export type EtaSource = Infer<typeof etaSourceValidator>;

// Learned seconds for the stretch between two consecutive stops, if known.
export type SegmentLookup = (
  fromStopId: number,
  toStopId: number,
) => number | undefined;

export function haversineKm(
  lat1: number,
  lon1: number,
  lat2: number,
  lon2: number,
): number {
  const R = 6371;
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.asin(Math.min(1, Math.sqrt(a)));
}

export const estimateSeconds = (km: number) => (km / AVG_SPEED_KMH) * 3600;

export const travelMinutes = (km: number) =>
  Math.round(estimateSeconds(km) / 60);

export function buildChain(stops: ChainStop[]): Chain {
  const cumKm = [0];
  for (let i = 1; i < stops.length; i++) {
    const a = stops[i - 1];
    const b = stops[i];
    cumKm.push(cumKm[i - 1] + haversineKm(a.lat, a.lon, b.lat, b.lon));
  }
  return { stops, cumKm };
}

export const segmentKm = (chain: Chain, i: number) =>
  chain.cumKm[i + 1] - chain.cumKm[i];

// Where a position sits along the trip: projected onto the straight line
// between consecutive stops. With `from` (a segment the bus is known to have
// reached) it never looks behind it, so routes that pass close to themselves
// don't jump back a leg.
export function project(
  chain: Chain,
  lat: number,
  lon: number,
  from?: number,
): Projection | null {
  const segments = chain.stops.length - 1;
  if (segments < 1) return null;
  if (from === undefined) return projectRange(chain, lat, lon, 0, segments - 1);
  const start = Math.min(from, segments - 1);
  const near = projectRange(
    chain,
    lat,
    lon,
    start,
    Math.min(segments - 1, start + 9),
  );
  if (near.offKm <= 0.25) return near;
  return projectRange(chain, lat, lon, start, segments - 1);
}

// The point `km` along the chain.
function pointAt(chain: Chain, km: number) {
  let i = 0;
  while (i < chain.stops.length - 2 && chain.cumKm[i + 1] < km) i++;
  const length = segmentKm(chain, i);
  const fraction =
    length === 0 ? 0 : Math.min(1, Math.max(0, (km - chain.cumKm[i]) / length));
  const a = chain.stops[i];
  const b = chain.stops[i + 1];
  return {
    lat: a.lat + fraction * (b.lat - a.lat),
    lon: a.lon + fraction * (b.lon - a.lon),
  };
}

// How much more chain lies between `km` and `to` than the bus covered from
// there to its fix: none when it drove that stretch, the stretch it cut short
// when it turned around before the end of a leg.
function cutKm(
  chain: Chain,
  km: number,
  to: Projection,
  fix: { lat: number; lon: number },
) {
  const point = pointAt(chain, km);
  return (
    Math.abs(to.progressKm - km) -
    haversineKm(point.lat, point.lon, fix.lat, fix.lon)
  );
}

// Where the bus went from `from`, having got as far as `reachedKm` on its run.
// Of the legs ahead the new position lies alongside about equally, only those
// its travel from there explains: a later leg back along the same street takes
// a turn, made near the turnaround stop and not halfway down the leg. Of
// those, the nearest one forward of where it got to, else the one it drove.
export function advance(
  chain: Chain,
  from: Projection,
  lat: number,
  lon: number,
  reachedKm = from.progressKm,
): Projection | null {
  const best = project(chain, lat, lon, from.segIdx);
  if (!best) return null;
  const last = Math.max(
    best.segIdx,
    Math.min(chain.stops.length - 2, from.segIdx + 9),
  );
  const fits: { fit: Projection; cut: number }[] = [];
  for (let i = from.segIdx; i <= last; i++) {
    const fit = projectRange(chain, lat, lon, i, i);
    const alongside = fit.fraction > 0 && fit.fraction < 1;
    if (
      i === best.segIdx ||
      (alongside && fit.offKm <= best.offKm + OVERLAP_KM)
    ) {
      fits.push({ fit, cut: cutKm(chain, reachedKm, fit, { lat, lon }) });
    }
  }
  const plain = fits.reduce((a, b) => (b.cut < a.cut ? b : a));
  const forward = fits.find(
    (f) =>
      f.cut <= plain.cut + TURN_KM && f.fit.progressKm >= reachedKm - JITTER_KM,
  );
  return (forward ?? plain).fit;
}

// The farthest a run got along its chain, and when.
export type Reached = { progressKm: number; at: number };

// One move of a bus along its run: where the fix puts it, the stops it passed
// and when, and how far it got if it's now back from there near a stop, where
// it may be turning around. A bus that came back from the farthest point it
// reached turned there, and passed the stops of the turn as it did.
export function follow(
  chain: Chain,
  from: Projection,
  fromAt: number,
  reached: Reached | undefined,
  fix: { lat: number; lon: number; at: number },
) {
  const farthest =
    reached && reached.progressKm > from.progressKm
      ? reached
      : { progressKm: from.progressKm, at: fromAt };
  const to = advance(chain, from, fix.lat, fix.lon, farthest.progressKm);
  if (!to) return null;
  const turnKm = cutKm(chain, farthest.progressKm, to, fix);
  const turned = cutKm(chain, from.progressKm, to, fix) > turnKm + JITTER_KM;
  const passes = stopPasses(
    chain,
    turned
      ? { ...farthest, turnKm }
      : { progressKm: from.progressKm, at: fromAt },
    { progressKm: to.progressKm, at: fix.at },
  );
  const nextStopKm =
    chain.cumKm.find((km) => km >= farthest.progressKm) ?? Infinity;
  const turning =
    to.progressKm < farthest.progressKm &&
    nextStopKm - farthest.progressKm <= AT_STOP_RADIUS_KM;
  return { to, passes, reached: turning ? farthest : undefined };
}

// A run's last step, taken as the bus already shows its next trip: Tranzy
// switches trips as a bus reaches its terminal, often before any fix puts it
// past the last stop. The run ends there when this fix is past that stop,
// passed in proportion to the distance driven to it, or at it, passed at the
// fix; null when the bus left its run anywhere else.
export function finish(
  chain: Chain,
  from: Projection,
  fromAt: number,
  reached: Reached | undefined,
  fix: { lat: number; lon: number; at: number },
) {
  const moved = follow(chain, from, fromAt, reached, fix);
  if (!moved) return null;
  const lastIdx = chain.stops.length - 1;
  const last = chain.stops[lastIdx];
  const leftKm = chain.cumKm[lastIdx] - from.progressKm;
  const past = moved.to.segIdx === lastIdx - 1 && moved.to.fraction === 1;
  const atLast =
    chain.cumKm[lastIdx] - moved.to.progressKm <= AT_STOP_RADIUS_KM &&
    haversineKm(fix.lat, fix.lon, last.lat, last.lon) <= AT_STOP_RADIUS_KM;
  if (!past && !atLast) return null;
  const at = past
    ? fromAt + (leftKm / (leftKm + moved.to.offKm)) * (fix.at - fromAt)
    : fix.at;
  const passes = moved.passes.filter((p) => p.stopIdx !== lastIdx);
  return { ...moved, passes: [...passes, { stopIdx: lastIdx, at }] };
}

export type RunProgress = {
  passedIdx?: number;
  passedAt?: number;
  prediction?: { stopIdx: number; madeAt: number };
  reached?: Reached;
  fixAt?: number;
  run?: { startedAt: number };
};

// the latest position a run was learned from
export const lastFixAt = ({ passedAt, prediction, fixAt }: RunProgress) =>
  Math.max(
    passedAt ?? -Infinity,
    prediction?.madeAt ?? -Infinity,
    fixAt ?? -Infinity,
  );

// What a stored run still says about a bus fixed at `at` on `tripId`:
// nothing once it changed trip, finished the run, or went untracked.
export function currentRun<P extends RunProgress>(
  stored: (P & { tripId: string }) | null | undefined,
  tripId: string,
  chain: Chain,
  at: number,
): Pick<P, "passedIdx" | "passedAt" | "prediction" | "reached" | "run"> {
  if (!stored || stored.tripId !== tripId) return {};
  const { passedIdx, passedAt, prediction, reached, run } = stored;
  if (
    passedIdx === chain.stops.length - 1 ||
    at - lastFixAt(stored) > RUN_GAP_MS
  ) {
    return {};
  }
  return { passedIdx, passedAt, prediction, reached, run };
}

// Where a bus is on its run: never behind the stop it last passed, and on a
// later leg along the same street only once it got to turn (`advance`), unless
// the position only fits behind it: then it started the run over.
export function locate(
  chain: Chain,
  lat: number,
  lon: number,
  passedIdx?: number,
  reached?: Reached,
): { position: Projection; restarted: boolean } | null {
  const anywhere = project(chain, lat, lon);
  if (passedIdx !== undefined) {
    const passedKm = chain.cumKm[passedIdx];
    const ahead = advance(
      chain,
      {
        segIdx: Math.min(passedIdx, chain.stops.length - 2),
        fraction: 0,
        progressKm: passedKm,
        offKm: 0,
      },
      lat,
      lon,
      Math.max(passedKm, reached?.progressKm ?? passedKm),
    );
    const behind =
      anywhere &&
      (ahead?.offKm ?? Infinity) > 0.25 &&
      anywhere.offKm + RESTART_MARGIN_KM < (ahead?.offKm ?? Infinity);
    if (ahead && ahead.offKm <= OFF_ROUTE_KM && !behind) {
      return { position: ahead, restarted: false };
    }
  }
  if (!anywhere || anywhere.offKm > OFF_ROUTE_KM) return null;
  return { position: anywhere, restarted: passedIdx !== undefined };
}

function projectRange(
  chain: Chain,
  lat: number,
  lon: number,
  from: number,
  to: number,
): Projection {
  const kmPerLon = 111.32 * Math.cos((lat * Math.PI) / 180);
  const kmPerLat = 110.57;
  let best: Projection = {
    segIdx: from,
    fraction: 0,
    progressKm: 0,
    offKm: Infinity,
  };
  for (let i = from; i <= to; i++) {
    const a = chain.stops[i];
    const b = chain.stops[i + 1];
    const bx = (b.lon - a.lon) * kmPerLon;
    const by = (b.lat - a.lat) * kmPerLat;
    const px = (lon - a.lon) * kmPerLon;
    const py = (lat - a.lat) * kmPerLat;
    const lengthSq = bx * bx + by * by;
    const fraction =
      lengthSq === 0
        ? 0
        : Math.min(1, Math.max(0, (px * bx + py * by) / lengthSq));
    const offKm = Math.hypot(px - fraction * bx, py - fraction * by);
    if (offKm < best.offKm) {
      best = {
        segIdx: i,
        fraction,
        progressKm:
          (1 - fraction) * chain.cumKm[i] + fraction * chain.cumKm[i + 1],
        offKm,
      };
    }
  }
  return best;
}

// The stops a bus went past between two fixes, each with the moment it
// passed, interpolated along the route. The first stop counts when the bus
// leaves it, timed back at the bus's pace so a layover there doesn't count.
// Stops in the `turnKm` a bus cut short turning at `from` count as it turned.
export function stopPasses(
  chain: Chain,
  from: { progressKm: number; at: number; turnKm?: number },
  to: { progressKm: number; at: number },
): { stopIdx: number; at: number }[] {
  const km = to.progressKm - from.progressKm;
  if (km <= 0 || to.at <= from.at) return [];
  const turnKm = Math.max(0, from.turnKm ?? 0);
  const drivenKm = km - turnKm;
  const passedAt = (stopKm: number) =>
    drivenKm <= 0
      ? from.at
      : from.at +
        (Math.max(0, stopKm - from.progressKm - turnKm) / drivenKm) *
          (to.at - from.at);
  const passes = [];
  if (from.progressKm <= AT_STOP_KM && to.progressKm > AT_STOP_KM) {
    passes.push({ stopIdx: 0, at: passedAt(0) });
  }
  for (let k = 1; k < chain.stops.length; k++) {
    const stopKm = chain.cumKm[k];
    if (stopKm > from.progressKm && stopKm <= to.progressKm) {
      passes.push({ stopIdx: k, at: passedAt(stopKm) });
    }
  }
  return passes;
}

// slower than walking or faster than a bus can go: a stuck tracker or a jump
const MIN_SEGMENT_KMH = 2;
const MAX_SEGMENT_KMH = 70;
// a longer gap between passes is missed fixes, not a measurement
export const MAX_STOPS_BETWEEN_PASSES = 3;

// Splits the time between two stop passes across the segments in between,
// in proportion to their length. Empty when the time is implausible.
export function segmentSamples(
  chain: Chain,
  fromIdx: number,
  fromAt: number,
  toIdx: number,
  toAt: number,
): { fromStopId: number; toStopId: number; seconds: number }[] {
  const gap = toIdx - fromIdx;
  if (gap < 1 || gap > MAX_STOPS_BETWEEN_PASSES || toAt <= fromAt) return [];
  const totalKm = chain.cumKm[toIdx] - chain.cumKm[fromIdx];
  const totalSeconds = (toAt - fromAt) / 1000;
  const kmh = totalKm / (totalSeconds / 3600);
  if (totalKm <= 0 || kmh < MIN_SEGMENT_KMH || kmh > MAX_SEGMENT_KMH) {
    return [];
  }
  const samples = [];
  for (let i = fromIdx; i < toIdx; i++) {
    samples.push({
      fromStopId: chain.stops[i].stopId,
      toStopId: chain.stops[i + 1].stopId,
      seconds: (totalSeconds * segmentKm(chain, i)) / totalKm,
    });
  }
  return samples;
}

export type SegmentEstimate = { seconds: number; samples: number };

// Running estimate that follows change but shrugs off one-off outliers:
// a mean while young, then an EWMA over samples clamped to [½×, 2×].
export function addSample(
  current: SegmentEstimate | undefined,
  seconds: number,
): SegmentEstimate {
  if (!current) return { seconds, samples: 1 };
  const samples = current.samples + 1;
  const clamped =
    current.samples >= MIN_SAMPLES
      ? Math.min(current.seconds * 2, Math.max(current.seconds / 2, seconds))
      : seconds;
  const alpha = Math.max(1 / samples, 0.15);
  return {
    seconds: current.seconds + alpha * (clamped - current.seconds),
    samples,
  };
}

// The hour's own estimate when it has enough samples, else the all-hours one.
export function learnedSeconds(
  hour: SegmentEstimate | undefined,
  allHours: SegmentEstimate | undefined,
): number | undefined {
  if (hour && hour.samples >= MIN_SAMPLES) return hour.seconds;
  if (allHours && allHours.samples >= MIN_SAMPLES) return allHours.seconds;
  return undefined;
}

export const ALL_HOURS = -1;
const DAY_TYPES: ServiceDay[] = ["lv", "s", "d"];

// Weekdays share their hours: Mon–Fri traffic differs less than the data we'd
// need to learn each day apart. 3 day types × 24 hours.
export function hourBucket(clock: {
  serviceDay: ServiceDay;
  minutes: number;
}): number {
  return (
    DAY_TYPES.indexOf(clock.serviceDay) * 24 +
    (Math.floor(clock.minutes / 60) % 24)
  );
}

// Seconds from `position` until the bus passes the chain's `targetIdx` stop:
// the rest of its current segment, then whole segments, learned where known.
export function predictSeconds(
  chain: Chain,
  position: Projection,
  targetIdx: number,
  learned: SegmentLookup,
): { seconds: number; source: EtaSource } {
  const offRoute = estimateSeconds(position.offKm);
  if (position.progressKm >= chain.cumKm[targetIdx]) {
    return { seconds: offRoute, source: "estimate" };
  }
  let seconds = offRoute;
  let allLearned = true;
  for (let i = position.segIdx; i < targetIdx; i++) {
    const share = i === position.segIdx ? 1 - position.fraction : 1;
    const known = learned(chain.stops[i].stopId, chain.stops[i + 1].stopId);
    if (known === undefined) allLearned = false;
    seconds += share * (known ?? estimateSeconds(segmentKm(chain, i)));
  }
  return { seconds, source: allLearned ? "learned" : "estimate" };
}
