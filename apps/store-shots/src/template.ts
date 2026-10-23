import {
  type Background,
  drawIsland,
  fileName,
  type Locale,
  type Slide,
  slides,
} from "./slides";

export const CANVAS = { width: 1320, height: 2868 };
export const FONT_FAMILY = "Busu Rounded";

const landingCss = await Bun.file(
  new URL("../../landing/src/styles/global.css", import.meta.url),
).text();
const brandTokens = landingCss.match(/@theme\s*{([^}]*)}/)?.[1];
if (!brandTokens) throw new Error("no @theme block in apps/landing global.css");

const palettes: Record<Background, { bg: string; fg: string }> = {
  mist: { bg: "var(--color-mist)", fg: "var(--color-ink)" },
  paper: { bg: "var(--color-paper)", fg: "var(--color-ink)" },
  lilac: { bg: "var(--color-bus-dark)", fg: "var(--color-tram)" },
  trolleybus: { bg: "var(--color-trolleybus)", fg: "var(--color-paper)" },
  tram: { bg: "var(--color-tram)", fg: "var(--color-paper)" },
};

export const styles = /* css */ `
  :root {${brandTokens}}
  @font-face {
    font-family: "${FONT_FAMILY}";
    src: url("/font/rounded.ttf");
    font-weight: 1 1000;
  }
  * { box-sizing: border-box; }
  html, body { margin: 0; }
  body { font-family: "${FONT_FAMILY}"; -webkit-font-smoothing: antialiased; }

  .slide {
    position: relative;
    width: ${CANVAS.width}px;
    height: ${CANVAS.height}px;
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

  .phone {
    --bezel: calc(var(--width) * 0.021);
    --screen-radius: calc(var(--width) * 0.14);
    position: absolute;
    width: var(--width);
    padding: var(--bezel);
    border-radius: calc(var(--screen-radius) + var(--bezel));
    background: #0d0d10;
    box-shadow: 0 24px 60px rgb(19 19 22 / 0.16);
  }
  .phone img {
    display: block;
    width: 100%;
    aspect-ratio: ${CANVAS.width} / ${CANVAS.height};
    object-fit: cover;
    border-radius: var(--screen-radius);
  }
  .island {
    position: absolute;
    top: calc(var(--bezel) + var(--width) * 0.03);
    left: 50%;
    width: 28%;
    aspect-ratio: 3.4;
    translate: -50%;
    border-radius: 999px;
    background: #000;
  }

  .phone-low .phone { --width: 1100px; left: 110px; top: var(--copy-height); }
  .phone-high .phone { --width: 1100px; left: 110px; bottom: var(--copy-height); }
  .two-phones .back { --width: 800px; left: 70px; top: 1060px; }
  .two-phones .front { --width: 920px; right: 70px; top: var(--copy-height); }
`;

// "\n" in copy forces a line break
export const toHtml = (text: string) =>
  text
    .replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`)
    .replaceAll("\n", "<br>");

export const phone = (src: string, className = "") =>
  `<div class="phone ${className}"><img src="/assets/${src}" alt="" decoding="sync">${drawIsland ? '<div class="island"></div>' : ""}</div>`;

export const page = (title: string, body: string, extraCss = "") =>
  `<!doctype html><html><head><meta charset="utf-8"><title>${title}</title><style>${styles}${extraCss}</style></head><body>${body}</body></html>`;

export function slideHtml(slide: Slide, locale: Locale) {
  const { bg, fg } = palettes[slide.background];
  const phones =
    slide.layout === "two-phones"
      ? phone(slide.screens[0][locale], "back") +
        phone(slide.screens[1][locale], "front")
      : phone(slide.screen[locale]);
  const subline = slide.subline
    ? `<p>${toHtml(slide.subline[locale])}</p>`
    : "";
  return page(
    slide.slug,
    `<main class="slide ${slide.layout}" style="--bg:${bg};--fg:${fg}">
      ${phones}
      <div class="copy"><h1>${toHtml(slide.headline[locale])}</h1>${subline}</div>
    </main>`,
  );
}

const SHEET_SCALE = 0.25;
const SHEET = { padding: 48, gap: 32, columns: 4 };
export const SHEET_WIDTH =
  SHEET.padding * 2 +
  SHEET.columns * CANVAS.width * SHEET_SCALE +
  (SHEET.columns - 1) * SHEET.gap;
const sheetCss = /* css */ `
  body { background: #fff; padding: ${SHEET.padding}px; color: var(--color-ink); }
  h2 { margin: 0 0 24px; font-size: 32px; font-weight: 800; }
  section + section { margin-top: 64px; }
  .grid { display: grid; grid-template-columns: repeat(${SHEET.columns}, ${CANVAS.width * SHEET_SCALE}px); gap: ${SHEET.gap}px; }
  figure { margin: 0; }
  figcaption { margin-top: 10px; font-size: 18px; font-weight: 600; color: var(--color-muted); }
  .cell { width: ${CANVAS.width * SHEET_SCALE}px; height: ${CANVAS.height * SHEET_SCALE}px; overflow: hidden; border-radius: 12px; }
  .cell > * { display: block; border: 0; width: ${CANVAS.width}px; height: ${CANVAS.height}px; transform: scale(${SHEET_SCALE}); transform-origin: 0 0; }
`;

// "live" frames the slide pages (preview); "output" shows the rendered PNGs (contact sheet)
export function sheetHtml(
  sheetLocales: readonly Locale[],
  source: "live" | "output",
) {
  const sections = sheetLocales.map((locale) => {
    const cells = slides.map((slide, i) => {
      const name = fileName(i, slide);
      const content =
        source === "live"
          ? `<iframe src="/slide/${locale}/${slide.slug}" loading="lazy"></iframe>`
          : `<img src="/assets/${locale}/${name}?v=${Date.now()}" alt="" decoding="sync">`;
      return `<figure><div class="cell">${content}</div><figcaption>${name}</figcaption></figure>`;
    });
    return `<section><h2>${locale}</h2><div class="grid">${cells.join("")}</div></section>`;
  });
  return page("Busu store shots", sections.join(""), sheetCss);
}
