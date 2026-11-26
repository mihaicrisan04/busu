// Browser-side: a line's vehicles out of /live.json, the city-wide snapshot
// the backend serves through the CDN (packages/backend/convex/live.ts), placed
// on the route map's frame. A vehicle without a trip has no direction and is
// left out (BUSU-129).
import { MAP_HEIGHT, MAP_WIDTH, type MapFrame, projector } from "./route-map";

export interface VehicleDot {
  label: string;
  tripId: string;
  x: number;
  y: number;
}

// a marker is drawn whole or not at all: a vehicle at the picture's edge or
// past it (a depot run, a detour) is left out. Half a marker, in map units.
const MARKER_HALF = { x: 20, y: 12 };

export function lineDots(
  snapshot: unknown,
  routeId: number,
  frame: MapFrame,
): VehicleDot[] {
  const rows = (snapshot as { vehicles?: unknown } | null)?.vehicles;
  if (!Array.isArray(rows)) return [];
  const project = projector(frame);
  return rows.flatMap((row): VehicleDot[] => {
    const {
      label,
      routeId: route,
      tripId,
      lat,
      lon,
    } = (row ?? {}) as Record<string, unknown>;
    if (
      route !== routeId ||
      typeof label !== "string" ||
      typeof tripId !== "string" ||
      typeof lat !== "number" ||
      typeof lon !== "number"
    ) {
      return [];
    }
    const [x, y] = project([lat, lon]);
    if (
      x < MARKER_HALF.x ||
      x > MAP_WIDTH - MARKER_HALF.x ||
      y < MARKER_HALF.y ||
      y > MAP_HEIGHT - MARKER_HALF.y
    ) {
      return [];
    }
    return [{ label, tripId, x, y }];
  });
}
