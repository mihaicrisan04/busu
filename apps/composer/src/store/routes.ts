import { html, type Routes } from "../core/server";
import { promos } from "./promo";
import { promoHtml, promoSheetHtml } from "./promo-template";
import { type Locale, locales, slides } from "./slides";
import { sheetHtml, slideHtml } from "./template";

const isLocale = (value: string): value is Locale =>
  locales.some((l) => l === value);

export const storeRoutes: Routes = {
  "": () => html(sheetHtml(locales, "live")),
  promos: () => html(promoSheetHtml(locales)),
  promo: ([slug, locale]) => {
    const promo = promos.find((p) => p.slug === slug);
    return promo && locale && isLocale(locale)
      ? html(promoHtml(promo, locale))
      : null;
  },
  sheet: ([locale]) =>
    locale && isLocale(locale) ? html(sheetHtml([locale], "output")) : null,
  slide: ([locale, slug]) => {
    const slide = slides.find((s) => s.slug === slug);
    return slide && locale && isLocale(locale)
      ? html(slideHtml(slide, locale))
      : null;
  },
};
