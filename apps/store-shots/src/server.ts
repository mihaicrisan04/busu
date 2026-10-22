import { join, normalize } from "node:path";
import { type Locale, locales, slides } from "./slides";
import { sheetHtml, slideHtml } from "./template";

export const ASSETS_DIR = normalize(
  join(import.meta.dir, "../../../assets/app-store"),
);
// the font ui-rounded resolves to in Safari; Playwright's WebKit doesn't map ui-rounded itself
const ROUNDED_FONT = "/System/Library/Fonts/SFNSRounded.ttf";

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
      if (route === "font") return file(ROUNDED_FONT);
      if (route === "assets") {
        const path = normalize(join(ASSETS_DIR, ...rest));
        return path.startsWith(ASSETS_DIR)
          ? file(path)
          : new Response("forbidden", { status: 403 });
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
