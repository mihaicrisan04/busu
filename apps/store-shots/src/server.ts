import { join, normalize } from "node:path";
import { promos } from "./promo";
import { promoHtml, promoSheetHtml } from "./promo-template";
import { type Locale, locales, slides } from "./slides";
import { sheetHtml, slideHtml } from "./template";

export const ASSETS_DIR = normalize(
  join(import.meta.dir, "../../../assets/app-store"),
);
// the font ui-rounded resolves to in Safari; Playwright's WebKit doesn't map ui-rounded itself
const ROUNDED_FONT = "/System/Library/Fonts/SFNSRounded.ttf";

const repo = (path: string) =>
  normalize(join(import.meta.dir, "../../..", path));
// brand files the promo art draws from, served at /brand/<name>
const BRAND_FILES: Record<string, string> = {
  "glyph-bus.png": repo("apps/landing/public/glyph-bus.png"),
  "glyph-tram.png": repo("apps/landing/public/glyph-tram.png"),
  "icon-bu.svg": repo(
    "apps/ios/Sources/Resources/AppIcons/AppIcon.icon/Assets/foreground-1.svg",
  ),
  "icon-su.svg": repo(
    "apps/ios/Sources/Resources/AppIcons/AppIcon.icon/Assets/foreground-2.svg",
  ),
};

const html = (body: string) =>
  new Response(body, {
    headers: { "content-type": "text/html; charset=utf-8" },
  });

const isLocale = (value: string): value is Locale =>
  locales.some((l) => l === value);

async function file(path: string) {
  const f = Bun.file(path);
  return (await f.exists())
    ? new Response(f)
    : new Response("not found", { status: 404 });
}

export function serve(port = 0) {
  return Bun.serve({
    port,
    fetch(req) {
      const { pathname } = new URL(req.url);
      const [, route, ...rest] = pathname.split("/").map(decodeURIComponent);

      if (route === "") return html(sheetHtml(locales, "live"));
      if (route === "promos") return html(promoSheetHtml(locales));
      if (route === "font") return file(ROUNDED_FONT);
      if (route === "brand") {
        const path = BRAND_FILES[rest[0] ?? ""];
        return path ? file(path) : new Response("not found", { status: 404 });
      }
      if (route === "assets") {
        const path = normalize(join(ASSETS_DIR, ...rest));
        return path.startsWith(ASSETS_DIR)
          ? file(path)
          : new Response("forbidden", { status: 403 });
      }
      if (route === "promo") {
        const [slug, locale] = rest;
        const promo = promos.find((p) => p.slug === slug);
        if (promo && locale && isLocale(locale))
          return html(promoHtml(promo, locale));
      }
      const [locale, slug] = rest;
      if (locale && isLocale(locale)) {
        if (route === "sheet") return html(sheetHtml([locale], "output"));
        const slide = slides.find((s) => s.slug === slug);
        if (route === "slide" && slide) return html(slideHtml(slide, locale));
      }
      return new Response("not found", { status: 404 });
    },
  });
}
