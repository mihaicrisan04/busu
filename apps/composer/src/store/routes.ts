import type { Locale } from "../core/copy";
import { html, type Routes } from "../core/server";
import { promos } from "./promo";
import { promoHtml, promoSheetHtml } from "./promo-template";
import { locales, type Store, stores } from "./slides";
import { sheetHtml, slideHtml } from "./template";

const isLocale = (value: string): value is Locale =>
  locales.some((l) => l === value);

// "sheet/<locale>" shows the rendered PNGs, "slide/<locale>/<slug>" one live slide
function shotRoute(store: Store, [kind, locale, slug]: string[]) {
  if (!kind) return html(sheetHtml(locales, "live", store));
  if (!locale || !isLocale(locale)) return null;
  if (kind === "sheet") return html(sheetHtml([locale], "output", store));
  const slide = stores[store].slides.find((s) => s.slug === slug);
  return kind === "slide" && slide
    ? html(slideHtml(slide, locale, store))
    : null;
}

export const storeRoutes: Routes = {
  "": () => shotRoute("appstore", []),
  sheet: (segments) => shotRoute("appstore", ["sheet", ...segments]),
  slide: (segments) => shotRoute("appstore", ["slide", ...segments]),
  play: (segments) => shotRoute("play", segments),
  promos: () => html(promoSheetHtml(locales)),
  promo: ([slug, locale]) => {
    const promo = promos.find((p) => p.slug === slug);
    return promo && locale && isLocale(locale)
      ? html(promoHtml(promo, locale))
      : null;
  },
};
