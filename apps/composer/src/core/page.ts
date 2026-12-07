import { join, normalize } from "node:path";

export const repo = (path: string) =>
  normalize(join(import.meta.dir, "../../../..", path));

export const FONT_FAMILY = "Busu Rounded";
// simctl captures in assets/app-store/raw are all this size
export const SCREEN = { width: 1320, height: 2868 };
// emulator captures in assets/app-store/raw-android (Pixel-class 1080 × 2400)
export const ANDROID_SCREEN = { width: 1080, height: 2400 };

const landingCss = await Bun.file(
  repo("apps/landing/src/styles/global.css"),
).text();
const brandTokens = landingCss.match(/@theme\s*{([^}]*)}/)?.[1];
if (!brandTokens) throw new Error("no @theme block in apps/landing global.css");

const baseStyles = /* css */ `
  :root {${brandTokens}}
  @font-face {
    font-family: "${FONT_FAMILY}";
    src: url("/font/rounded.ttf");
    font-weight: 1 1000;
  }
  * { box-sizing: border-box; }
  html, body { margin: 0; }
  body { font-family: "${FONT_FAMILY}"; -webkit-font-smoothing: antialiased; }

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
    aspect-ratio: ${SCREEN.width} / ${SCREEN.height};
    object-fit: cover;
    border-radius: var(--screen-radius);
  }
  .phone.android {
    --bezel: calc(var(--width) * 0.018);
    --screen-radius: calc(var(--width) * 0.075);
  }
  .phone.android img { aspect-ratio: ${ANDROID_SCREEN.width} / ${ANDROID_SCREEN.height}; }
  /* centred on the status bar row of the capture */
  .camera {
    position: absolute;
    top: calc(var(--bezel) + var(--width) * 0.044);
    left: 50%;
    width: 3.4%;
    aspect-ratio: 1;
    translate: -50%;
    border-radius: 50%;
    background: #000;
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
`;

// "\n" in copy forces a line break
export const toHtml = (text: string) =>
  text
    .replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`)
    .replaceAll("\n", "<br>");

export type Cutout = "island" | "camera" | null;

// src is relative to the repo's assets/ directory; captures mostly come without the cutout, so it's drawn
export const phone = (src: string, className = "", cutout: Cutout = "island") =>
  `<div class="phone ${className}"><img src="/assets/${src}" alt="" decoding="sync">${cutout ? `<div class="${cutout}"></div>` : ""}</div>`;

export const page = (title: string, body: string, css: string) =>
  `<!doctype html><html><head><meta charset="utf-8"><title>${title}</title><style>${baseStyles}${css}</style></head><body>${body}</body></html>`;

// contact sheets: every slide scaled down in a captioned cell
export const SHEET = { padding: 48, gap: 32 };
export const sheetCss = /* css */ `
  body { background: #fff; padding: ${SHEET.padding}px; color: var(--color-ink); }
  figure { margin: 0; }
  figcaption { margin-top: 10px; font-size: 18px; font-weight: 600; color: var(--color-muted); }
  .cell { overflow: hidden; border-radius: 12px; }
  .cell > * { display: block; border: 0; transform-origin: 0 0; }
`;

export const sheetCell = (
  content: string,
  caption: string,
  size?: { width: number; height: number },
) =>
  `<figure><div class="cell"${size ? ` style="width:${size.width}px;height:${size.height}px"` : ""}>${content}</div><figcaption>${caption}</figcaption></figure>`;

// the preview's list of posts or emails, each linking to its locales
export const indexHtml = (
  title: string,
  route: string,
  entries: { slug: string; locales: readonly string[] }[],
) =>
  `<!doctype html><meta charset="utf-8"><title>${title}</title><body style="font:20px system-ui;padding:40px"><h1>${title}</h1>${entries
    .map(
      (e) =>
        `<p>${e.slug}: ${e.locales.map((l) => `<a href="/${route}/${e.slug}/${l}">${l}</a>`).join(" · ")}</p>`,
    )
    .join("")}</body>`;
