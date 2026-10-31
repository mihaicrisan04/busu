import { toHtml } from "../core/page";
import { type Art, event, listing, type Promo, promos } from "./promo";
import { fileName, type Locale, type Localized, slides } from "./slides";
import { page, phone } from "./template";

export const viewport = (promo: Promo) => ({
  width: promo.size.width / promo.scale,
  height: promo.size.height / promo.scale,
});

// iOS system green, the Vinerea Verde colour in the app
const GREEN = "#34c759";

const LEAF = `<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M20.6 3.2c-9.1.2-15.2 4.3-15.9 11.4-.1 1.2.1 2.4.6 3.5-.8 1.2-1.5 2.2-2 2.8l1.2 1c.6-.7 1.4-1.9 2.4-3.3 1 .5 2.2.8 3.4.8 7.7 0 11.2-6.7 10.3-16.2Z"/><path fill="none" stroke="var(--vein)" stroke-width="1.3" stroke-linecap="round" d="M8.4 17.6c2.3-4 5.3-7.2 8.8-9.7"/></svg>`;

const glyph = (name: "bus" | "tram") =>
  `<span class="glyph" style="mask-image:url(/brand/glyph-${name}.png)"></span>`;

// the bu/su app icon from its flat source layers, without Icon Composer lighting
const appIcon = (className: string) =>
  `<div class="app-icon ${className}"><img src="/brand/icon-bu.svg" alt=""><img src="/brand/icon-su.svg" alt=""></div>`;

// ---- the transit-map illustration, laid out on a 100 × 100 square ----

type Point = [number, number];
const path = (points: Point[]) =>
  points.map(([x, y], i) => `${i ? "L" : "M"}${x} ${y}`).join(" ");

// biome-ignore format: map coordinates read best one line per path
const lines = {
  tram: [[-60, 24], [20, 24], [44, 48], [56, 48], [80, 72], [160, 72]],
  trolleybus: [[-60, 76], [20, 76], [44, 52], [56, 52], [80, 28], [160, 28]],
  bus: [[50, -60], [50, 160]],
} satisfies Record<string, Point[]>;

// biome-ignore format: map coordinates read best one line per path
const stops: Point[] = [
  [6, 24], [32, 36], [68, 60], [94, 72],
  [6, 76], [32, 64], [68, 40], [94, 28],
  [50, 12], [50, 70], [50, 86], [-20, 24], [120, 72], [-20, 76], [120, 28],
];

const badges = [
  { mode: "tram", glyph: "tram", label: "101", at: [32, 36] },
  { mode: "trolleybus", glyph: "bus", label: "25", at: [68, 40] },
  { mode: "bus", glyph: "bus", label: "35", at: [50, 30] },
] as const;

const palettes = {
  network: {
    bg: "var(--color-trolleybus)",
    river: "color-mix(in srgb, var(--color-trolleybus) 82%, var(--color-tram))",
    tram: "var(--color-tram-dark)",
    trolleybus: "var(--color-trolleybus-dark)",
    bus: "var(--color-bus-dark)",
  },
  "vinerea-verde": {
    bg: "var(--color-tram)",
    river: "color-mix(in srgb, var(--color-tram) 80%, black)",
    tram: "var(--color-tram-dark)",
    trolleybus: "var(--color-trolleybus-dark)",
    bus: GREEN,
  },
};

function artHtml(art: Art, canvas: { width: number; height: number }) {
  const colors = palettes[art.variant];
  const side = art.zoom * Math.max(canvas.width, canvas.height);
  const left = canvas.width * (0.5 + art.x / 100) - side / 2;
  const top = canvas.height * (0.5 + art.y / 100) - side / 2;

  const svg = `<svg viewBox="0 0 100 100" aria-hidden="true">
    <path class="river" d="M-60 58 C -28 66, -10 55, 12 58 S 28 70, 50 64 S 86 54, 110 62 S 140 70, 160 60" stroke="${colors.river}"/>
    ${Object.entries(lines)
      .map(
        ([mode, points]) =>
          `<path class="line" d="${path(points)}" stroke="${colors[mode as keyof typeof lines]}"/>`,
      )
      .join("")}
    ${stops.map(([x, y]) => `<circle class="stop" cx="${x}" cy="${y}" r="1.1"/>`).join("")}
  </svg>`;

  const hub =
    art.variant === "vinerea-verde"
      ? `<div class="hub leaf" style="--vein:${GREEN}">${LEAF}</div>`
      : `<div class="hub station"></div>`;

  const badgeHtml = badges
    .map(
      (b) =>
        `<div class="badge ${b.mode}" style="left:${b.at[0]}%;top:${b.at[1]}%">${glyph(b.glyph)}${art.numbers ? `<b>${b.label}</b>` : ""}</div>`,
    )
    .join("");

  return `<div class="art" style="--bg:${colors.bg};width:${side}px;height:${side}px;left:${left}px;top:${top}px">${svg}${hub}${badgeHtml}</div>`;
}

const artCss = /* css */ `
  .canvas { position: relative; overflow: hidden; background: var(--bg); color: var(--color-paper); container-type: size; }
  .art { position: absolute; container-type: size; }
  .art svg { position: absolute; inset: 0; width: 100%; height: 100%; overflow: visible; }
  .art .river { fill: none; stroke-width: 7; stroke-linecap: round; }
  .art .line { fill: none; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
  .art .stop { fill: var(--color-paper); stroke: var(--bg); stroke-width: 0.5; }

  .hub, .badge { position: absolute; translate: -50% -50%; }
  .hub.station { left: 50%; top: 50%; width: 9cqw; height: 9cqw; border-radius: 50%; background: var(--color-paper); border: 2.2cqw solid var(--color-bus-dark); box-shadow: 0 0 0 1.1cqw var(--bg); }
  .hub.leaf { left: 50%; top: 50%; width: 15cqw; height: 15cqw; border-radius: 50%; background: ${GREEN}; color: var(--color-paper); display: grid; place-items: center; border: 1.1cqw solid var(--bg); }
  .hub.leaf svg { position: static; width: 58%; height: 58%; }

  .badge { display: flex; align-items: center; gap: 1cqw; height: 7.2cqw; padding-inline: 1.8cqw; border-radius: 2cqw; background: var(--color-paper); font-size: 4.4cqw; font-weight: 800; letter-spacing: -0.01em; }
  .badge b { font-weight: 800; line-height: 1; }
  .badge .glyph { width: 4cqw; height: 4cqw; background: currentColor; mask: no-repeat center / contain; }
  .badge.tram { background: var(--color-tram); color: var(--color-paper); box-shadow: 0 0 0 0.5cqw var(--color-tram-dark); }
  .badge.trolleybus { color: var(--color-trolleybus); }
  .badge.bus { color: var(--color-bus); }

  .app-icon { position: relative; aspect-ratio: 1; border-radius: 22.37%; background: var(--color-trolleybus); overflow: hidden; }
  .app-icon img { position: absolute; inset: 0; width: 100%; height: 100%; }
  .app-icon.full-bleed { width: 100%; border-radius: 0; }
`;

// ---- headers: the screenshot language in landscape ----

const headerCss = /* css */ `
  .header { --bg: var(--color-tram); }
  .header .promo-copy { position: absolute; left: 8cqw; top: 0; bottom: 0; width: 46cqw; display: flex; flex-direction: column; justify-content: center; gap: 6cqh; }
  .header .app-icon { width: 17cqh; }
  .header h1 { margin: 0; font-size: 13cqh; font-weight: 800; line-height: 1.04; letter-spacing: -0.015em; }
  .header .phone { --width: 46cqh; top: 12cqh; }
  .header .phone.back { left: 52cqw; top: 22cqh; }
  .header .phone.front { left: calc(52cqw + 38cqh); }
  .wide .promo-copy { gap: 5cqh; }
  .wide .app-icon { width: 19cqh; }
  .wide h1 { font-size: 15cqh; }
  .wide .phone { --width: 66cqh; top: 14cqh; }
  .wide .phone.back { left: 52cqw; top: 26cqh; }
  .wide .phone.front { left: calc(52cqw + 56cqh); }
`;

function headerHtml(
  promo: Promo,
  headline: Localized,
  screens: [Localized, Localized],
  locale: Locale,
) {
  const wide = promo.size.width / promo.size.height > 2;
  return `<main class="canvas header ${wide ? "wide" : ""}">
    ${phone(screens[0][locale], "back")}${phone(screens[1][locale], "front")}
    <div class="promo-copy">${appIcon("")}<h1>${toHtml(headline[locale])}</h1></div>
  </main>`;
}

// ---- Google Play feature graphic: copy left, map right, no device frames ----

const playCss = /* css */ `
  .play { --bg: var(--color-trolleybus); }
  .play .promo-copy { position: absolute; left: 7cqw; top: 0; bottom: 0; width: 44cqw; display: flex; flex-direction: column; justify-content: center; gap: 4cqh; }
  .play .name { font-size: 7.5cqh; font-weight: 700; color: var(--color-bus-dark); }
  .play h1 { margin: 0; font-size: 12cqh; font-weight: 800; line-height: 1.04; letter-spacing: -0.015em; }
`;

// ---- App Store search on an iPhone 17 Pro (402 × 874 pt), a review aid ----

const searchCss = /* css */ `
  .search { --bg: #fff; color: #000; font-family: system-ui, -apple-system, sans-serif; }
  .status { height: 62px; padding: 21px 30px 0 46px; display: flex; justify-content: space-between; font-size: 17px; font-weight: 600; }
  .status .icons { display: flex; gap: 6px; align-items: center; }
  .title { padding: 6px 20px 10px; font-size: 34px; font-weight: 700; letter-spacing: 0.01em; }
  .result { padding: 6px 20px 26px; }
  .result .row { display: flex; align-items: center; gap: 12px; }
  .result .app-icon { width: 64px; border: 0.5px solid rgb(0 0 0 / 0.08); }
  .result .meta { flex: 1; min-width: 0; }
  .result .name { font-size: 17px; font-weight: 600; }
  .result .subtitle { margin-top: 2px; font-size: 14px; color: #8a8a8e; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .result .get { padding: 6px 20px; border-radius: 99px; background: #eeeef3; color: #0a84ff; font-size: 16px; font-weight: 700; }
  .shots { margin-top: 14px; display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
  .shots img { display: block; width: 100%; aspect-ratio: 1320 / 2868; border-radius: 12px; border: 0.5px solid rgb(0 0 0 / 0.1); }
  .event-card { position: relative; margin-top: 14px; aspect-ratio: 16 / 9; border-radius: 14px; overflow: hidden; }
  .event-card img { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; }
  .event-card .overlay { position: absolute; inset: auto 0 0; padding: 40px 14px 12px; background: linear-gradient(transparent, rgb(0 0 0 / 0.55)); color: #fff; }
  .event-card .badge-text { font-size: 11px; font-weight: 700; opacity: 0.8; letter-spacing: 0.02em; }
  .event-card .event-name { font-size: 20px; font-weight: 700; }
  .event-card .event-desc { font-size: 14px; opacity: 0.9; }
  .placeholder .app-icon { background: #e5e5ea; }
  .placeholder .bar { height: 12px; width: 60%; border-radius: 6px; background: #e5e5ea; }
  .placeholder .bar + .bar { margin-top: 8px; width: 40%; }
  .placeholder .shots div { aspect-ratio: 1320 / 2868; border-radius: 12px; background: #f2f2f7; }
  .search-field { position: absolute; left: 20px; right: 20px; bottom: 34px; height: 48px; border-radius: 99px; background: #f2f2f7; display: flex; align-items: center; gap: 8px; padding-inline: 18px; font-size: 17px; }
  .search-field .glass { color: #8a8a8e; }
`;

const STATUS_ICONS = `<span class="icons"><svg width="18" height="12" viewBox="0 0 18 12"><rect x="0" y="8" width="3" height="4" rx="1"/><rect x="5" y="5.5" width="3" height="6.5" rx="1"/><rect x="10" y="3" width="3" height="9" rx="1"/><rect x="15" y="0" width="3" height="12" rx="1"/></svg><svg width="16" height="12" viewBox="0 0 16 12"><path d="M8 12 5.5 9.2a3.5 3.5 0 0 1 5 0Z M2.6 6.3a7.6 7.6 0 0 1 10.8 0l-1.5 1.5a5.5 5.5 0 0 0-7.8 0Z M0 3.5a11.3 11.3 0 0 1 16 0l-1.4 1.5a9.3 9.3 0 0 0-13.2 0Z"/></svg><svg width="27" height="13" viewBox="0 0 27 13"><rect x="0.5" y="0.5" width="23" height="12" rx="3.5" fill="none" stroke="currentColor" opacity="0.4"/><rect x="2" y="2" width="20" height="9" rx="2"/><rect x="24.5" y="4" width="1.8" height="5" rx="0.9" opacity="0.4"/></svg></span>`;

const SEARCH_TITLE: Localized = { ro: "Căutare", en: "Search" };
const GET: Localized = { ro: "Obține", en: "Get" };

function searchHtml(withEvent: boolean, locale: Locale) {
  const firstThree = slides
    .slice(0, 3)
    .map(
      (slide, i) =>
        `<img src="/assets/app-store/${locale}/${fileName(i, slide)}" alt="" decoding="sync">`,
    )
    .join("");
  const media = withEvent
    ? `<div class="event-card"><img src="/assets/app-store/promo/event/vinerea-verde-card.png" alt="" decoding="sync"><div class="overlay"><div class="badge-text">${event.badge[locale]}</div><div class="event-name">${event.name[locale]}</div><div class="event-desc">${event.description[locale]}</div></div></div>`
    : `<div class="shots">${firstThree}</div>`;
  return `<main class="canvas search">
    <div class="status"><span>9:41</span>${STATUS_ICONS}</div>
    <div class="title">${SEARCH_TITLE[locale]}</div>
    <section class="result">
      <div class="row">${appIcon("")}<div class="meta"><div class="name">${listing.name}</div><div class="subtitle">${listing.subtitle[locale]}</div></div><span class="get">${GET[locale]}</span></div>
      ${media}
    </section>
    <section class="result placeholder">
      <div class="row"><div class="app-icon"></div><div class="meta"><div class="bar"></div><div class="bar"></div></div></div>
      <div class="shots"><div></div><div></div><div></div></div>
    </section>
    <div class="search-field"><span class="glass">⌕</span>busu</div>
  </main>`;
}

export function promoHtml(promo: Promo, locale: Locale) {
  const { width, height } = viewport(promo);
  const { scene } = promo;
  const body =
    scene.type === "search"
      ? searchHtml(scene.withEvent, locale)
      : scene.type === "header"
        ? headerHtml(promo, scene.headline, scene.screens, locale)
        : scene.type === "icon"
          ? `<main class="canvas">${appIcon("full-bleed")}</main>`
          : scene.type === "play"
            ? `<main class="canvas play">${artHtml(scene.art, { width, height })}<div class="promo-copy"><div class="name">${listing.name}</div><h1>${toHtml(scene.headline[locale])}</h1></div></main>`
            : `<main class="canvas" style="--bg:${palettes[scene.art.variant].bg}">${artHtml(scene.art, { width, height })}</main>`;
  return page(
    promo.slug,
    body,
    `.canvas { width: ${width}px; height: ${height}px; }${artCss}${headerCss}${playCss}${searchCss}`,
  );
}

// every promo in every locale, framed live (preview)
export function promoSheetHtml(locales: readonly Locale[]) {
  const cells = promos.flatMap((promo) =>
    (promo.localized ? locales : locales.slice(0, 1)).map((locale) => {
      const { width, height } = viewport(promo);
      const scale = Math.min(560 / width, 560 / height);
      return `<figure><div class="cell" style="width:${width * scale}px;height:${height * scale}px"><iframe src="/promo/${promo.slug}/${locale}" style="width:${width}px;height:${height}px;transform:scale(${scale})"></iframe></div><figcaption>${promo.kind}/${promo.localized ? `${locale}/` : ""}${promo.slug}</figcaption></figure>`;
    }),
  );
  return page(
    "Busu promo art",
    `<div class="grid">${cells.join("")}</div>`,
    /* css */ `
      body { background: #fff; padding: 48px; color: var(--color-ink); }
      .grid { display: flex; flex-wrap: wrap; gap: 32px; align-items: flex-end; }
      figure { margin: 0; }
      figcaption { margin-top: 10px; font-size: 18px; font-weight: 600; color: var(--color-muted); }
      .cell { overflow: hidden; border-radius: 12px; }
      .cell iframe { display: block; border: 0; transform-origin: 0 0; }
    `,
  );
}
