import { join, normalize } from "node:path";
import { repo } from "./page";

export const ASSETS_DIR = repo("assets");
// the font ui-rounded resolves to in Safari; Playwright's WebKit doesn't map ui-rounded itself
const ROUNDED_FONT = "/System/Library/Fonts/SFNSRounded.ttf";

// brand files the art draws from, served at /brand/<name>
const BRAND_FILES: Record<string, string> = {
  "glyph-bus.png": repo("apps/landing/public/glyph-bus.png"),
  "glyph-tram.png": repo("apps/landing/public/glyph-tram.png"),
  "icon.png": repo("apps/landing/public/icon.png"),
  "icon-bu.svg": repo(
    "apps/ios/Sources/Resources/AppIcons/AppIcon.icon/Assets/foreground-1.svg",
  ),
  "icon-su.svg": repo(
    "apps/ios/Sources/Resources/AppIcons/AppIcon.icon/Assets/foreground-2.svg",
  ),
};

export const html = (body: string) =>
  new Response(body, {
    headers: { "content-type": "text/html; charset=utf-8" },
  });

const notFound = () => new Response("not found", { status: 404 });

async function file(path: string) {
  const f = Bun.file(path);
  return (await f.exists()) ? new Response(f) : notFound();
}

// a route handler gets the path segments after its own name and returns null when nothing matches
export type Routes = Record<
  string,
  (segments: string[]) => Response | null | Promise<Response | null>
>;

export function serve(routes: Routes, port = 0) {
  return Bun.serve({
    port,
    async fetch(req) {
      const { pathname } = new URL(req.url);
      const [, route = "", ...rest] = pathname
        .split("/")
        .map(decodeURIComponent);

      if (route === "font") return file(ROUNDED_FONT);
      if (route === "brand") {
        const path = BRAND_FILES[rest[0] ?? ""];
        return path ? file(path) : notFound();
      }
      if (route === "assets") {
        const path = normalize(join(ASSETS_DIR, ...rest));
        return path.startsWith(ASSETS_DIR)
          ? file(path)
          : new Response("forbidden", { status: 403 });
      }
      return (await routes[route]?.(rest)) ?? notFound();
    },
  });
}
