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

export type EtaSource = "learned" | "estimate";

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

// Where the bus went from `from`: of the legs ahead the new position fits
// about equally well, the nearest one forward. A bus coming back along the
// street it went out on turns at the far end instead of reversing.
export function advance(
  chain: Chain,
  from: Projection,
  lat: number,
  lon: number,
): Projection | null {
  const best = project(chain, lat, lon, from.segIdx);
  if (!best) return null;
  const last = Math.max(
    best.segIdx,
    Math.min(chain.stops.length - 2, from.segIdx + 9),
  );
  let forward: Projection | null = null;
  for (let i = from.segIdx; i <= last; i++) {
    const fit = projectRange(chain, lat, lon, i, i);
    if (
      fit.offKm <= best.offKm + OVERLAP_KM &&
      fit.progressKm >= from.progressKm - JITTER_KM &&
      (!forward || fit.progressKm < forward.progressKm)
    ) {
      forward = fit;
    }
  }
  return forward ?? best;
}

export type RunProgress = {
  passedIdx?: number;
  passedAt?: number;
  prediction?: { stopIdx: number; madeAt: number };
  fixAt?: number;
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
): Pick<P, "passedIdx" | "passedAt" | "prediction"> {
  if (!stored || stored.tripId !== tripId) return {};
  const { passedIdx, passedAt, prediction } = stored;
  if (
    passedIdx === chain.stops.length - 1 ||
    at - lastFixAt(stored) > RUN_GAP_MS
  ) {
    return {};
  }
  return { passedIdx, passedAt, prediction };
}

// Where a bus is on its run, never behind the stop it last passed, unless the
// position only fits behind it: then it started the run over.
export function locate(
  chain: Chain,
  lat: number,
  lon: number,
  passedIdx?: number,
): { position: Projection; restarted: boolean } | null {
  const anywhere = project(chain, lat, lon);
  if (passedIdx !== undefined) {
    const ahead = project(chain, lat, lon, passedIdx);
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
        progressKm: chain.cumKm[i] + fraction * segmentKm(chain, i),
        offKm,
      };
    }
  }
  return best;
}

// The stops a bus went past between two fixes, each with the moment it
// passed, interpolated along the route. The first stop counts when the bus
// leaves it, timed back at the bus's pace so a layover there doesn't count.
export function stopPasses(
  chain: Chain,
  from: { progressKm: number; at: number },
  to: { progressKm: number; at: number },
): { stopIdx: number; at: number }[] {
  const km = to.progressKm - from.progressKm;
  if (km <= 0 || to.at <= from.at) return [];
  const passedAt = (stopKm: number) =>
    from.at + ((stopKm - from.progressKm) / km) * (to.at - from.at);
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
