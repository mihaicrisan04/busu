import {
  ANDROID_SCREEN,
  page as corePage,
  phone as corePhone,
  SCREEN,
  toHtml,
} from "../core/page";
import {
  type Background,
  drawIsland,
  fileName,
  type Locale,
  type Slide,
  type Store,
  stores,
} from "./slides";

export const CANVAS = SCREEN;

interface Size {
  width: number;
  height: number;
}

// Play asks for 9:16 at 1080 × 1920. The slides are laid out at 1440 × 2560 so the
// App Store type sizes carry over, then resampled to `output`.
export const canvases: Record<Store, Size & { output?: Size }> = {
  appstore: CANVAS,
  play: { width: 1440, height: 2560, output: { width: 1080, height: 1920 } },
};

// the capture width each set expects; narrower screens get flagged
export const screenWidths: Record<Store, number> = {
  appstore: SCREEN.width,
  play: ANDROID_SCREEN.width,
};

const palettes: Record<Background, { bg: string; fg: string }> = {
  mist: { bg: "var(--color-mist)", fg: "var(--color-ink)" },
  paper: { bg: "var(--color-paper)", fg: "var(--color-ink)" },
  lilac: { bg: "var(--color-bus-dark)", fg: "var(--color-tram)" },
  trolleybus: { bg: "var(--color-trolleybus)", fg: "var(--color-paper)" },
  tram: { bg: "var(--color-tram)", fg: "var(--color-paper)" },
};

const styles = /* css */ `
  .slide {
    position: relative;
    overflow: hidden;
    background: var(--bg);
    color: var(--fg);
  }

  .copy {
    position: absolute;
    inset-inline: 0;
    height: var(--copy-height);
    padding-inline: 110px;
    display: flex;
    flex-direction: column;
    justify-content: center;
    text-align: center;
  }
  .slide { --copy-height: 760px; }
  .phone-high { --copy-height: 680px; }
  .phone-low .copy, .two-phones .copy { top: 0; padding-top: 40px; }
  .phone-high .copy { bottom: 0; padding-bottom: 20px; }

  h1 {
    margin: 0;
    font-size: 128px;
    font-weight: 800;
    line-height: 1.04;
    letter-spacing: -0.015em;
    text-wrap: balance;
  }
  p {
    margin: 36px 0 0;
    font-size: 52px;
    font-weight: 600;
    line-height: 1.25;
    color: color-mix(in srgb, var(--fg) 72%, var(--bg));
    text-wrap: balance;
  }

  .phone-low .phone { --width: 1100px; left: 110px; top: var(--copy-height); }
  .phone-high .phone { --width: 1100px; left: 110px; bottom: var(--copy-height); }
  .two-phones .back { --width: 800px; left: 70px; top: 1060px; }
  .two-phones .front { --width: 920px; right: 70px; top: var(--copy-height); }

  /* the 9:16 Play canvas is shorter, so the copy and the phone shrink */
  .play { --copy-height: 640px; }
  .play.phone-high { --copy-height: 600px; }
  .play.phone-low .phone, .play.phone-high .phone { --width: 1000px; left: 220px; }
  .play.two-phones .back { --width: 720px; left: 90px; top: 900px; }
  .play.two-phones .front { --width: 800px; right: 90px; }
`;

// store screens are paths under assets/app-store/
export const phone = (
  src: string,
  className = "",
  store: Store = "appstore",
) =>
  store === "play"
    ? corePhone(`app-store/${src}`, `android ${className}`, "camera")
    : corePhone(`app-store/${src}`, className, drawIsland ? "island" : null);

export const page = (title: string, body: string, extraCss = "") =>
  corePage(title, body, styles + extraCss);

export function slideHtml(slide: Slide, locale: Locale, store: Store) {
  const { bg, fg } = palettes[slide.background];
  const { width, height } = canvases[store];
  const phones =
    slide.layout === "two-phones"
      ? phone(slide.screens[0][locale], "back", store) +
        phone(slide.screens[1][locale], "front", store)
      : phone(slide.screen[locale], "", store);
  const subline = slide.subline
    ? `<p>${toHtml(slide.subline[locale])}</p>`
    : "";
  return page(
    slide.slug,
    `<main class="slide ${store} ${slide.layout}" style="--bg:${bg};--fg:${fg};width:${width}px;height:${height}px">
      ${phones}
      <div class="copy"><h1>${toHtml(slide.headline[locale])}</h1>${subline}</div>
    </main>`,
  );
}

const SHEET_SCALE = 0.25;
const SHEET = { padding: 48, gap: 32, columns: 4 };
export const sheetWidth = (store: Store) =>
  SHEET.padding * 2 +
  SHEET.columns * canvases[store].width * SHEET_SCALE +
  (SHEET.columns - 1) * SHEET.gap;
const sheetCss = (canvas: Size) => /* css */ `
  body { background: #fff; padding: ${SHEET.padding}px; color: var(--color-ink); }
  h2 { margin: 0 0 24px; font-size: 32px; font-weight: 800; }
  section + section { margin-top: 64px; }
  .grid { display: grid; grid-template-columns: repeat(${SHEET.columns}, ${canvas.width * SHEET_SCALE}px); gap: ${SHEET.gap}px; }
  figure { margin: 0; }
  figcaption { margin-top: 10px; font-size: 18px; font-weight: 600; color: var(--color-muted); }
  .cell { width: ${canvas.width * SHEET_SCALE}px; height: ${canvas.height * SHEET_SCALE}px; overflow: hidden; border-radius: 12px; }
  .cell > * { display: block; border: 0; width: ${canvas.width}px; height: ${canvas.height}px; transform: scale(${SHEET_SCALE}); transform-origin: 0 0; }
`;

// /slide/… for the App Store, /play/slide/… for Google Play
export const slidePath = (store: Store, locale: Locale, slug: string) =>
  `${store === "play" ? "/play" : ""}/slide/${locale}/${slug}`;

// "live" frames the slide pages (preview); "output" shows the rendered PNGs (contact sheet)
export function sheetHtml(
  sheetLocales: readonly Locale[],
  source: "live" | "output",
  store: Store,
) {
  const { slides, dir } = stores[store];
  const sections = sheetLocales.map((locale) => {
    const cells = slides.map((slide, i) => {
      const name = fileName(i, slide);
      const output = [dir, locale, name].filter(Boolean).join("/");
      // output PNGs may be resampled smaller than the canvas, so they stretch to fill the cell
      const content =
        source === "live"
          ? `<iframe src="${slidePath(store, locale, slide.slug)}" loading="lazy"></iframe>`
          : `<img src="/assets/app-store/${output}?v=${Date.now()}" alt="" decoding="sync">`;
      return `<figure><div class="cell">${content}</div><figcaption>${name}</figcaption></figure>`;
    });
    return `<section><h2>${locale}</h2><div class="grid">${cells.join("")}</div></section>`;
  });
  return page(
    store === "play" ? "Busu Play shots" : "Busu store shots",
    sections.join(""),
    sheetCss(canvases[store]),
  );
}
