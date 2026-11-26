// Route map geometry for a line page: fit every direction's route into one
// fixed frame in Web Mercator (directions often take different streets, and a
// shared frame keeps the map still when riders switch between them), the same projection and zoom maths as Mapbox's static images
// (512px world at zoom 0), so our SVG route and stops land exactly on the
// downloaded base map.
import type { LatLon } from "./transit";

// about a phone's width in CSS px, so the map's own labels render at their
// natural size (the image itself is fetched @2x)
export const MAP_WIDTH = 400;
export const MAP_HEIGHT = 260;
const PADDING = 24;
const TILE = 512;
const MAX_ZOOM = 16;

export interface RouteInput {
  shape: LatLon[];
  stops: LatLon[];
}

// the map's centre and zoom: all it takes to place a coordinate on it
export interface MapFrame {
  lat: number;
  lon: number;
  zoom: number;
}

export interface RouteMap extends MapFrame {
  // per input route, in order: SVG path of the line and its stop positions
  routes: { path: string; stops: { x: number; y: number }[] }[];
}

const worldX = (lon: number) => (lon + 180) / 360;
const worldY = (lat: number) => {
  const sin = Math.sin((lat * Math.PI) / 180);
  return 0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI);
};
const lonOf = (x: number) => x * 360 - 180;
const latOf = (y: number) =>
  (Math.atan(Math.sinh(Math.PI * (1 - 2 * y))) * 180) / Math.PI;

// Where a coordinate lands on a frame's map, in SVG units. The build draws
// routes and stops with it and the browser places live vehicles with it.
export function projector(frame: MapFrame) {
  const scale = TILE * 2 ** frame.zoom;
  const [cx, cy] = [worldX(frame.lon), worldY(frame.lat)];
  return ([lat, lon]: LatLon): [number, number] => [
    (worldX(lon) - cx) * scale + MAP_WIDTH / 2,
    (worldY(lat) - cy) * scale + MAP_HEIGHT / 2,
  ];
}

// Douglas–Peucker in screen pixels: drops points the eye can't see
function simplify(
  points: [number, number][],
  tolerance: number,
): [number, number][] {
  if (points.length < 3) return points;
  const [ax, ay] = points[0];
  const [bx, by] = points[points.length - 1];
  const length = Math.hypot(bx - ax, by - ay) || 1;
  let farthest = 0;
  let index = 0;
  for (let i = 1; i < points.length - 1; i++) {
    const [px, py] = points[i];
    const distance =
      Math.abs((bx - ax) * (ay - py) - (ax - px) * (by - ay)) / length;
    if (distance > farthest) {
      farthest = distance;
      index = i;
    }
  }
  if (farthest <= tolerance) return [points[0], points[points.length - 1]];
  return [
    ...simplify(points.slice(0, index + 1), tolerance).slice(0, -1),
    ...simplify(points.slice(index), tolerance),
  ];
}

export function routeMap(routes: RouteInput[]): RouteMap | null {
  const all = routes.flatMap((r) => [...r.shape, ...r.stops]);
  if (all.length < 2) return null;
  const xs = all.map(([, lon]) => worldX(lon));
  const ys = all.map(([lat]) => worldY(lat));
  const [minX, maxX, minY, maxY] = [
    Math.min(...xs),
    Math.max(...xs),
    Math.min(...ys),
    Math.max(...ys),
  ];
  const fit = Math.min(
    (MAP_WIDTH - 2 * PADDING) / ((maxX - minX || 1e-9) * TILE),
    (MAP_HEIGHT - 2 * PADDING) / ((maxY - minY || 1e-9) * TILE),
  );
  const zoom = Math.min(MAX_ZOOM, Math.floor(Math.log2(fit) * 100) / 100);
  const frame = {
    lat: latOf((minY + maxY) / 2),
    lon: lonOf((minX + maxX) / 2),
    zoom,
  };
  const project = projector(frame);
  const round = (n: number) => Math.round(n * 10) / 10;
  return {
    ...frame,
    routes: routes.map(({ shape, stops }) => {
      const line = simplify(
        (shape.length > 1 ? shape : stops).map(project),
        0.6,
      );
      return {
        path:
          line.length > 1
            ? `M${line.map(([x, y]) => `${round(x)} ${round(y)}`).join("L")}`
            : "",
        stops: stops
          .map(project)
          .map(([x, y]) => ({ x: round(x), y: round(y) })),
      };
    }),
  };
}

export type MapScheme = "light" | "dark";

// Mapbox's muted light/dark styles keep the purple route the loudest thing
export function staticMapUrl(
  map: RouteMap,
  scheme: MapScheme,
  token: string,
): string {
  const style = scheme === "dark" ? "dark-v11" : "light-v11";
  const center = `${map.lon.toFixed(5)},${map.lat.toFixed(5)},${map.zoom}`;
  return `https://api.mapbox.com/styles/v1/mapbox/${style}/static/${center}/${MAP_WIDTH}x${MAP_HEIGHT}@2x?access_token=${token}`;
}
