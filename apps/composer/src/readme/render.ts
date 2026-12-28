// Draws the pictures in README.md and README.ro.md into docs/images/readme: one bus line that runs down the page.
//
// - Every picture floats, and a panel is as wide as the column, so each one starts exactly where the last one ends.
//   Panels float right and pieces left: the <br clear="right"> then keeps a heading below the panel, beside its piece.
// - A piece has to be a little taller than the text beside it: `fit` measures that on the rendered README.
// - The line is always X px from the left. Panels are fluid SVGs (width 100%, no viewBox), so that holds at any width.
// - Nothing depends on the theme: GitHub rewrites theme queries for readers who picked one and drops the width.
// - Words are outlines and screens are data URIs, because GitHub blocks everything an SVG would load.
import { mkdir, readFile, writeFile } from "node:fs/promises";
import { join } from "node:path";
import { create } from "fontkitten";
import sharp from "sharp";
import type { Locale } from "../core/copy";
import { repo } from "../core/page";
import { github } from "./github";

const OUT = repo("docs/images/readme");
const SHOTS = "assets/screenshots/ios-LOCALE-2026-12-28";

const PURPLE = {
  deep: "#4B2E83",
  mid: "#6D44B8",
  soft: "#9173D6",
  pale: "#D0C2F7",
};
const GREEN = { mid: "#1F6946", soft: "#2B9664", pale: "#83DBB2" };
const INK = "#1B1030";

type Size = { x: number; width: number; stop: number };
const WIDE: Size = { x: 30, width: 14, stop: 11 };
const NARROW: Size = { x: 18, width: 10, stop: 8 };

const loaded = create(
  await readFile(
    repo("apps/android/app/src/main/res/font/intern_extrabold.ttf"),
  ),
);
if (loaded.isCollection) throw new Error("expected a single font");
const font = loaded;

const TIGHT = font.unitsPerEm * 0.025;
const widest = (lines: string[]) =>
  Math.max(
    ...lines.map((line) =>
      font
        .glyphsForString(line)
        .reduce((sum, glyph) => sum + glyph.advanceWidth - TIGHT, 0),
    ),
  ) / font.unitsPerEm;
// the font size, or a smaller one that keeps the lines within `width`
const sizeFor = (lines: string[], size: number, width: number) =>
  Math.min(size, Math.floor(width / widest(lines)));

function words(
  lines: string[],
  x: number,
  y: number,
  size: number,
  fill: string,
) {
  const scale = size / font.unitsPerEm;
  return lines
    .map((line, i) => {
      let pen = 0;
      const glyphs = font.glyphsForString(line).map((glyph) => {
        const at = pen;
        pen += glyph.advanceWidth - TIGHT;
        return `<path transform="translate(${Math.round(at)} 0)" d="${glyph.path.toSVG()}"/>`;
      });
      return `<g fill="${fill}" transform="translate(${x} ${y + i * size * 0.98}) scale(${scale.toFixed(5)} ${(-scale).toFixed(5)})">${glyphs.join("")}</g>`;
    })
    .join("");
}

const track = (d: string, color: string, size: Size) =>
  `<path d="${d}" fill="none" stroke="${color}" stroke-width="${size.width}"/>`;

const stop = (x: number, y: number, color: string, size: Size) =>
  `<circle cx="${x}" cy="${y}" r="${size.stop}" fill="#fff" stroke="${color}" stroke-width="${size.width * 0.4}"/>`;

// the direction arrows the apps draw on an open line
function arrow(x: number, y: number, color: string, size: Size, turn = 0) {
  const a = size.width * 0.24;
  return `<path transform="translate(${x} ${y}) rotate(${turn})" d="M${-a} ${-a / 2}L0 ${a / 2}L${a} ${-a / 2}" fill="none" stroke="${color}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>`;
}

// anchors what's inside to a point across the panel; coordinates inside count from there
const from = (percent: number, body: string) =>
  `<svg x="${percent}%" overflow="visible">${body}</svg>`;

const across = (
  y: number,
  left: number,
  right: number,
  color: string,
  size: Size,
) =>
  `<svg x="${left}" y="${y - size.width / 2}" overflow="visible"><rect width="100%" height="${size.width}" fill="${color}" style="width:calc(100% - ${left + right}px)"/></svg>`;

const R = 34; // how tight the line turns

// in at the top, right along `top`, down the far side behind the phone, back along the bottom and out
function loop(
  height: number,
  top: number,
  color: string,
  arrows: string,
  size = WIDE,
) {
  const { x } = size;
  const bottom = height - 40;
  const far = -44;
  return (
    track(`M${x} -1V${top - R}Q${x} ${top} ${x + R} ${top}h1`, color, size) +
    across(top, x + R, -far + R, color, size) +
    from(
      100,
      track(
        `M${far - R - 1} ${top}h1Q${far} ${top} ${far} ${top + R}V${bottom - R}Q${far} ${bottom} ${far - R} ${bottom}h-1`,
        color,
        size,
      ),
    ) +
    across(bottom, x + 24, -far + R, color, size) +
    track(
      `M${x + 25} ${bottom}h-1Q${x} ${bottom} ${x} ${bottom + 24}V${height}`,
      color,
      size,
    ) +
    [0, 1, 2, 3]
      .map((i) => arrow(x + 80 + i * 70, bottom, arrows, size, 90))
      .join("")
  );
}

// a vehicle as the map shows it
function vehicle(x: number, y: number, line: string, color: string, scale = 1) {
  const w = 22 + line.length * 15;
  return `<g transform="translate(${x} ${y}) scale(${scale})"><rect x="${-w / 2}" y="-18" width="${w}" height="36" rx="12" fill="#fff"/>${words([line], -line.length * 6.9, 8, 22, color)}</g>`;
}

async function icon(file: string) {
  const svg = await readFile(
    repo(`apps/ios/Sources/Resources/AppIcons/AppIcon.icon/Assets/${file}.svg`),
    "utf8",
  );
  const letters = svg.match(/<path[^>]*\/>/)?.[0];
  if (!letters) throw new Error(`no letters in ${file}.svg`);
  return letters;
}
const wordmark = (
  await Promise.all([icon("foreground-1"), icon("foreground-2")])
).join("");
// top left of the letters at x, y
const logo = (x: number, y: number, width: number) => {
  const scale = width / 554;
  return `<g transform="translate(${x} ${y}) scale(${scale.toFixed(4)}) translate(-235 -198)">${wordmark}</g>`;
};

const FRAME = { width: 823, height: 1663 };
const SCREEN = { width: 764, height: 1640, left: 29, top: 13, radius: 112 };

async function phone(
  shot: string,
  locale: Locale,
  width: number,
  visible: number,
) {
  const corners = Buffer.from(
    `<svg width="${SCREEN.width}" height="${SCREEN.height}"><rect width="100%" height="100%" rx="${SCREEN.radius}"/></svg>`,
  );
  const screen = await sharp(
    repo(join(SHOTS.replace("LOCALE", locale), `${shot}.png`)),
  )
    .resize(SCREEN.width, SCREEN.height, { fit: "fill" })
    .ensureAlpha()
    .composite([{ input: corners, blend: "dest-in" }])
    .png()
    .toBuffer();
  const framed = await sharp({
    create: { ...FRAME, channels: 4, background: "#0000" },
  })
    .composite([
      { input: screen, left: SCREEN.left, top: SCREEN.top },
      { input: repo("apps/landing/public/phone-frame.png") },
    ])
    .png()
    .toBuffer();
  const height = Math.min(
    visible,
    Math.floor((width * FRAME.height) / FRAME.width),
  );
  const webp = await sharp(framed)
    .resize(width * 2)
    .extract({ left: 0, top: 0, width: width * 2, height: height * 2 })
    .webp({ quality: 80, smartSubsample: true })
    .toBuffer();
  return (x: number, y: number) =>
    `<image x="${x}" y="${y}" width="${width}" height="${height}" href="data:image/webp;base64,${webp.toString("base64")}"/>`;
}

// the line runs on for TAIL px under each panel, which adds to the space above the next heading
const TAIL = 12;
const panel = (
  height: number,
  background: string,
  body: string,
  color: string,
  size: Size,
) =>
  `<svg xmlns="http://www.w3.org/2000/svg" width="100%" height="${height + TAIL}"><rect width="100%" height="${height}" fill="${background}"/>${body}${track(`M${size.x} ${height}v${TAIL + 1}`, color, size)}</svg>\n`;

const save = async (name: string, svg: string) => {
  const path = join(OUT, `${name}.svg`);
  await mkdir(join(path, ".."), { recursive: true });
  await writeFile(path, svg);
};

const COPY = {
  en: {
    hero: ["Every bus", "in Cluj,", "live."],
    map: ["See where", "your bus is."],
    timetable: ["Every", "departure,", "all week."],
    friday: ["Fridays", "are free."],
  },
  ro: {
    hero: ["Autobuzele", "din Cluj,", "live."],
    map: ["Vezi unde e", "autobuzul tău."],
    timetable: ["Toate plecările,", "toată", "săptămâna."],
    friday: ["Vinerea", "e pe gratis."],
  },
};

async function hero(locale: Locale) {
  const lines = COPY[locale].hero;
  const { x } = WIDE;
  const y = 344;
  await save(
    `${locale}/hero`,
    panel(
      400,
      PURPLE.mid,
      words(lines, x + 50, 116, sizeFor(lines, 84, 452), "#fff") +
        from(100, logo(-264, 54, 212)) +
        across(y, x + R, 60, PURPLE.pale, WIDE) +
        track(
          `M${x + R + 1} ${y}h-1Q${x} ${y} ${x} ${y + R}V400`,
          PURPLE.pale,
          WIDE,
        ) +
        [0, 1, 2, 3, 5, 6]
          .map((i) => arrow(x + 90 + i * 64, y, PURPLE.mid, WIDE, 90))
          .join("") +
        from(100, stop(-60, y, PURPLE.pale, WIDE)) +
        vehicle(x + 90 + 4 * 64, y, "25", PURPLE.mid, 1.15),
      PURPLE.soft,
      WIDE,
    ),
  );
  const s = NARROW;
  await save(
    `${locale}/hero-s`,
    panel(
      400,
      PURPLE.mid,
      logo(24, 32, 96) +
        words(lines, 24, 206, 52, "#fff") +
        across(358, s.x + 24, 36, PURPLE.pale, s) +
        track(`M${s.x + 25} 358h-1Q${s.x} 358 ${s.x} 382V400`, PURPLE.pale, s) +
        from(100, stop(-36, 358, PURPLE.pale, s)) +
        from(50, vehicle(0, 358, "25", PURPLE.mid)),
      PURPLE.soft,
      s,
    ),
  );
}

type Scene = {
  name: "map" | "timetable" | "friday";
  shot: string;
  background: string;
  text: string;
  line: string;
  arrows: string;
  next: string; // the line's color below the panel
  vehicle: { line: string; color: string };
};
const SCENES: Scene[] = [
  {
    name: "map",
    shot: "map",
    background: PURPLE.pale,
    text: INK,
    line: PURPLE.mid,
    arrows: "#fff",
    next: PURPLE.soft,
    vehicle: { line: "24B", color: PURPLE.mid },
  },
  {
    name: "timetable",
    shot: "timetable",
    background: PURPLE.deep,
    text: "#fff",
    line: PURPLE.pale,
    arrows: PURPLE.deep,
    next: GREEN.soft,
    vehicle: { line: "25", color: PURPLE.mid },
  },
  {
    name: "friday",
    shot: "map-friday-green",
    background: GREEN.mid,
    text: "#fff",
    line: GREEN.pale,
    arrows: GREEN.mid,
    next: PURPLE.soft,
    vehicle: { line: "102", color: GREEN.mid },
  },
];

async function scene(it: Scene, locale: Locale) {
  const lines = COPY[locale][it.name];
  const height = 440;
  const size = sizeFor(lines, 64, 384);
  const wide = await phone(it.shot, locale, 252, height - 54);
  await save(
    `${locale}/${it.name}`,
    panel(
      height,
      it.background,
      loop(height, 48, it.line, it.arrows) +
        words(
          lines,
          WIDE.x + 50,
          220 - ((lines.length - 2) * size) / 2,
          size,
          it.text,
        ) +
        vehicle(WIDE.x + 180, 48, it.vehicle.line, it.vehicle.color, 1.15) +
        from(100, wide(-346, 54)),
      it.next,
      WIDE,
    ),
  );
  const s = NARROW;
  const top = 52 + lines.length * 38;
  const tall = top + 320;
  const narrow = await phone(it.shot, locale, 210, 320);
  await save(
    `${locale}/${it.name}-s`,
    panel(
      tall,
      it.background,
      track(`M${s.x} -1V${tall}`, it.line, s) +
        [0, 1, 2, 3, 4, 5]
          .map((i) => arrow(s.x, 40 + i * 70, it.arrows, s))
          .join("") +
        words(lines, s.x + 34, 56, 36, it.text) +
        from(50, narrow(-92, top)),
      it.next,
      s,
    ),
  );
}

// The line beside a section's text, in the order of the README.
const PIECES: Record<
  string,
  { color?: string; links?: boolean; last?: boolean }
> = {
  start: {},
  board: { links: true },
  map: {},
  timetable: {},
  friday: { color: GREEN.soft },
  more: {},
  build: {},
  end: { last: true },
};
// each picture's window widths, with the narrowest README column in them: text is longest there
const VIEWS = [
  { suffix: "", window: 1280, column: 838, size: WIDE, width: 60 },
  { suffix: "-m", window: 768, column: 406, size: NARROW, width: 32 },
  { suffix: "-s", window: 360, column: 294, size: NARROW, width: 32 },
];

// how much taller than its text a piece is; under 40 px the <br> doesn't fit beside it and pushes the next heading down
const SLACK = 44;

type Fit = { height: number; stop: number; links: number[] };

async function piece(
  path: string,
  name: string,
  view: (typeof VIEWS)[number],
  fit: Fit,
) {
  const { color = PURPLE.soft, links, last } = PIECES[name];
  const { size, width } = view;
  const end = last ? fit.stop : fit.height + 1;
  const spurs = links ? fit.links : [];
  const marks = [fit.stop, ...spurs.map((y) => y - 16)];
  let arrows = "";
  for (let y = fit.stop + 60; y < end - 20; y += 60)
    if (marks.every((mark) => Math.abs(mark - y) > 22))
      arrows += arrow(size.x, y, "#fff", size);
  await save(
    path,
    `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${fit.height}">${spurs
      .map(
        (y) =>
          `<path d="M${size.x} ${y - size.width * 1.4}Q${size.x} ${y} ${size.x + size.width} ${y}H${width - size.width / 4}" fill="none" stroke="${color}" stroke-width="${size.width / 2}" stroke-linecap="round"/>`,
      )
      .join(
        "",
      )}${track(`M${size.x} -1V${end}`, color, size)}${arrows}${stop(size.x, fit.stop, color, size)}</svg>\n`,
  );
}

// Cuts every piece to the text GitHub puts beside it. In page order, because each height moves what comes after.
async function fit() {
  const site = await github();
  for (const locale of ["en", "ro"] as const)
    for (const view of VIEWS) {
      const names = Object.keys(PIECES);
      const path = (name: string) => `${locale}/line-${name}${view.suffix}`;
      for (const name of names)
        await piece(path(name), name, view, {
          height: 100,
          stop: 15,
          links: [],
        });
      const page = await site.open(locale, view.window, view.column);
      const fits = await page.evaluate((slack) => {
        const middle = (el: Element) => {
          const range = document.createRange();
          range.selectNodeContents(el);
          const [first] = range.getClientRects();
          return first.top + first.height / 2;
        };
        const all = [
          ...document.querySelectorAll<HTMLElement>("img,h1,h2,p,li,pre"),
        ].filter(
          (el) => el instanceof HTMLImageElement || el.textContent?.trim(),
        );
        const fits: Record<string, Fit> = {};
        all.forEach((img, i) => {
          const name =
            img instanceof HTMLImageElement &&
            img.currentSrc.match(/\/line-([a-z]+)/)?.[1];
          if (!name) return;
          const next = all.findIndex(
            (el, n) => n > i && el instanceof HTMLImageElement,
          );
          const text = all.slice(i + 1, next < 0 ? undefined : next);
          img.style.width = `${img.width}px`; // or it keeps the picture's proportions
          img.style.height = "4000px";
          const { top } = img.getBoundingClientRect();
          const height =
            Math.ceil(
              Math.max(...text.map((el) => el.getBoundingClientRect().bottom)) -
                top,
            ) + slack;
          fits[name] = {
            height,
            stop: Math.round(middle(text[0]) - top),
            links: text
              .filter((el) => el.tagName === "P")
              .map((el) => Math.round(middle(el) - top)),
          };
          img.style.height = `${height}px`;
        });
        return fits;
      }, SLACK);
      await page.close();
      for (const name of names) {
        if (!fits[name])
          throw new Error(`${path(name)}.svg isn't in the README`);
        await piece(path(name), name, view, fits[name]);
      }
    }
  await site.close();
}

for (const locale of ["en", "ro"] as const) {
  await hero(locale);
  for (const it of SCENES) await scene(it, locale);
}
// joins two pieces with no panel between them: as wide as the column, so the next piece can't sit beside the last
for (const [suffix, size] of [
  ["", WIDE],
  ["-s", NARROW],
] as const)
  await save(
    `joint${suffix}`,
    `<svg xmlns="http://www.w3.org/2000/svg" width="100%" height="${TAIL}">${track(`M${size.x} -1V${TAIL + 1}`, PURPLE.soft, size)}</svg>\n`,
  );
await fit();
