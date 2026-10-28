// Build-time base maps for the route widget: each line's frame is fetched once
// from Mapbox's static API (light + dark), converted to WebP and cached by its
// geometry, so riders load a small image from our CDN and never hit Mapbox.
// `integrations/route-maps.ts` copies the referenced files into dist/maps.
import { createHash } from "node:crypto";
import { existsSync, mkdirSync } from "node:fs";
import { join } from "node:path";
import sharp from "sharp";
import { type MapScheme, type RouteMap, staticMapUrl } from "./route-map";

// cwd-based: this module is bundled into dist/ at build time, so its own URL
// says nothing about where the app lives
export const MAP_CACHE_DIR = join(
  process.cwd(),
  "node_modules/.cache/busu-maps",
);

export async function mapImages(
  map: RouteMap,
): Promise<Record<MapScheme, string> | null> {
  const token = import.meta.env.MAPBOX_TOKEN as string | undefined;
  if (!token) return null;
  mkdirSync(MAP_CACHE_DIR, { recursive: true });
  const urls = {} as Record<MapScheme, string>;
  for (const scheme of ["light", "dark"] as const) {
    const remote = staticMapUrl(map, scheme, token);
    const name = `${createHash("sha1").update(remote.split("?")[0]).digest("hex").slice(0, 16)}.webp`;
    const file = join(MAP_CACHE_DIR, name);
    if (!existsSync(file)) {
      const res = await fetch(remote);
      if (!res.ok) {
        console.warn(`[orar] map ${scheme} failed: HTTP ${res.status}`);
        return null;
      }
      await sharp(Buffer.from(await res.arrayBuffer()))
        .webp({ quality: 72 })
        .toFile(file);
    }
    urls[scheme] = `/maps/${name}`;
  }
  return urls;
}
