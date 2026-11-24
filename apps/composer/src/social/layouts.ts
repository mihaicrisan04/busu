import { type Locale, type Text, text } from "../core/copy";
import { page, phone, toHtml } from "../core/page";
import {
  type Frame,
  frames,
  HANDLE,
  type Post,
  type Slide,
  type Tone,
  type Visual,
} from "./post";

const FEED = frames.feed;
const MARGIN = 88;

const tones: Record<Tone, string> = {
  light:
    "--bg:var(--color-paper);--fg:var(--color-ink);--body:#3d3848;--accent:var(--color-mid);--soft:var(--color-muted)",
  brand:
    "--bg:var(--color-mid);--fg:var(--color-paper);--body:var(--color-paper);--accent:var(--color-soft-dark);--soft:var(--color-soft-dark)",
  dark: "--bg:var(--color-ink);--fg:var(--color-paper);--body:#d6d3de;--accent:var(--color-mid-dark);--soft:#8b8796",
};

const styles = /* css */ `
  body { background: var(--bg); }
  .frame { position: relative; overflow: hidden; background: var(--bg); }
  .slide {
    position: relative;
    width: ${FEED.width}px;
    height: ${FEED.height}px;
    overflow: hidden;
    display: flex;
    flex-direction: column;
    padding: 150px ${MARGIN}px 0;
    background: var(--bg);
    color: var(--fg);
  }
  /* on TikTok the slide keeps its feed layout but runs to the bottom edge, so phones still bleed off it */
  .tiktok .slide { position: absolute; left: 0; top: ${frames.tiktok.slideTop}px; height: ${frames.tiktok.height - frames.tiktok.slideTop}px; }
  .tiktok .footer { display: none; }

  h1, h2, p { margin: 0; text-wrap: balance; }
  .hook { font-size: 112px; font-weight: 800; line-height: 1.02; letter-spacing: -0.04em; }
  .title { font-size: 76px; font-weight: 800; line-height: 1.04; letter-spacing: -0.035em; }
  .kicker { font-size: 30px; font-weight: 700; letter-spacing: 0.01em; color: var(--accent); margin-bottom: 22px; }
  .sub { font-size: 36px; font-weight: 500; line-height: 1.3; color: var(--soft); margin-top: 28px; }
  .body { display: flex; flex-direction: column; gap: 22px; margin-top: 34px; max-width: 760px; }
  .body p { font-size: 34px; font-weight: 500; line-height: 1.3; color: var(--body); text-wrap: pretty; }

  .cover { align-items: center; text-align: center; padding-top: 150px; }
  .setup { justify-content: center; padding-top: 0; }
  .setup .body { gap: 34px; margin-top: 0; max-width: 700px; }
  .setup .body p { font-size: 40px; color: var(--fg); }

  .visual { flex: 1; position: relative; min-height: 0; margin-top: 64px; }
  .visual.centered { display: flex; align-items: center; justify-content: center; padding-bottom: 120px; }
  .visual .phone { --width: 620px; left: 50%; translate: -50%; top: 0; }
  /* the whole phone fits the space under the title: 2.22 is the framed screen's height / width */
  .phones-full .visual, .phones-bare .visual { container-type: size; margin-bottom: 110px; }
  .phones-full .visual .phone, .phones-bare .visual .phone { --width: min(620px, calc(100cqh / 2.22)); }
  .phones-bare .phone { padding: 0; background: none; border-radius: var(--screen-radius); box-shadow: 0 18px 50px rgb(19 19 22 / 0.14), 0 0 0 2px rgb(19 19 22 / 0.06); }
  .phones-bare .island { display: none; }
  .glyph { width: 300px; height: 300px; background: var(--accent); mask: center / contain no-repeat; -webkit-mask: center / contain no-repeat; }
  .glyph.bus { mask-image: url(/brand/glyph-bus.png); -webkit-mask-image: url(/brand/glyph-bus.png); }
  .glyph.tram { mask-image: url(/brand/glyph-tram.png); -webkit-mask-image: url(/brand/glyph-tram.png); }
  .cutout { max-width: 560px; max-height: 520px; object-fit: contain; }
  .icon { width: 260px; height: 260px; border-radius: 58px; }


  .number { justify-content: center; padding-top: 0; }
  .number .value { font-size: 300px; font-weight: 800; line-height: 0.9; letter-spacing: -0.05em; color: var(--accent); margin-top: 24px; }
  .number .value small { font-size: 110px; letter-spacing: -0.03em; margin-left: 12px; }
  .number .sub { color: var(--body); max-width: 760px; }

  .items { display: flex; flex-direction: column; margin-top: 56px; max-width: 800px; }
  .items p { display: flex; align-items: center; gap: 28px; padding: 30px 0; border-bottom: 2px solid color-mix(in srgb, var(--fg) 12%, transparent); font-size: 38px; font-weight: 600; line-height: 1.2; }
  .items p::before { content: ""; flex: none; width: 26px; height: 26px; border-radius: 7px; background: var(--accent); }

  .cta { align-items: center; text-align: center; padding-top: 170px; }
  .cta .lead { font-size: 38px; font-weight: 500; line-height: 1.3; color: var(--body); max-width: 760px; }
  .cta .keyword { font-size: 120px; font-weight: 800; line-height: 1; letter-spacing: -0.04em; color: var(--accent); margin-top: 26px; }
  .cta .visual { width: 100%; margin-top: 70px; }
  .cta .visual.centered { padding-bottom: 200px; }

  .meme { align-items: center; text-align: center; padding-top: 130px; }
  .meme .line, .end .line { font-size: 42px; font-weight: 500; line-height: 1.28; max-width: 820px; }
  .meme .visual { width: 100%; margin-top: 56px; }
  .end { align-items: center; justify-content: center; text-align: center; padding-top: 0; gap: 64px; }
  .end .icon { width: 200px; height: 200px; border-radius: 45px; }

  .footer { position: absolute; left: ${MARGIN}px; right: ${MARGIN}px; bottom: 56px; display: flex; justify-content: space-between; align-items: center; font-size: 24px; font-weight: 600; color: var(--soft); }
  .footer svg { width: 34px; height: 34px; }
  .swipe { position: absolute; right: ${MARGIN}px; bottom: 64px; display: flex; align-items: center; gap: 12px; padding: 20px 30px 20px 36px; border-radius: 999px; background: var(--accent); color: var(--color-paper); font-size: 32px; font-weight: 700; }
  .swipe svg { width: 34px; height: 34px; }
  .tiktok .swipe { display: none; }
`;

const ARROW = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12h14M13 6l6 6-6 6"/></svg>`;

function visualHtml(visual: Visual, locale: Locale) {
  switch (visual.kind) {
    case "phone":
      return `<div class="visual">${phone(text(visual.screen, locale))}</div>`;
    case "glyph":
      return `<div class="visual centered"><span class="glyph ${visual.mode}"></span></div>`;
    case "icon":
      return `<div class="visual centered"><img class="icon" src="/brand/icon.png" alt=""></div>`;
    case "image":
      return `<div class="visual centered"><img class="cutout" src="/assets/${visual.src}" alt="" decoding="sync"></div>`;
  }
}

const SWIPE: Record<Locale, string> = { ro: "swipe", en: "swipe" };

const CTA_KEYWORD: Record<Locale, string> = {
  ro: "link în bio",
  en: "link in bio",
};

function bodyHtml(slide: Slide, locale: Locale) {
  const t = (value: Text) => toHtml(text(value, locale));
  const paragraphs = (lines: Text[] = []) =>
    lines.length
      ? `<div class="body">${lines.map((l) => `<p>${t(l)}</p>`).join("")}</div>`
      : "";
  const visual = (v?: Visual) => (v ? visualHtml(v, locale) : "");

  switch (slide.layout) {
    case "cover":
      return `<h1 class="hook">${t(slide.hook)}</h1>${slide.sub ? `<p class="sub">${t(slide.sub)}</p>` : ""}${visual(slide.visual)}`;
    case "setup":
      return paragraphs(slide.lines);
    case "content":
      return `${slide.kicker ? `<div class="kicker">${t(slide.kicker)}</div>` : ""}<h2 class="title">${t(slide.title)}</h2>${paragraphs(slide.body)}${visual(slide.visual)}`;
    case "number":
      return `${slide.title ? `<h2 class="title">${t(slide.title)}</h2>` : ""}<div class="value">${t(slide.value)}${slide.unit ? `<small>${t(slide.unit)}</small>` : ""}</div>${slide.caption ? `<p class="sub">${t(slide.caption)}</p>` : ""}`;
    case "list":
      return `<h2 class="title">${t(slide.title)}</h2><div class="items">${slide.items.map((i) => `<p>${t(i)}</p>`).join("")}</div>`;
    case "cta":
      return `<p class="lead">${t(slide.lead)}</p><div class="keyword">${toHtml(slide.keyword ? text(slide.keyword, locale) : CTA_KEYWORD[locale])}</div>${visualHtml(slide.visual ?? { kind: "icon" }, locale)}`;
    case "meme":
      return `<p class="line">${t(slide.line)}</p>${visual(slide.visual)}`;
    case "end":
      return `<p class="line">${t(slide.line)}</p><img class="icon" src="/brand/icon.png" alt="">`;
  }
}

const hasFooter = (slide: Slide) =>
  slide.layout !== "cta" && slide.layout !== "end";

export function slideHtml(
  post: Post,
  index: number,
  locale: Locale,
  frame: Frame,
) {
  const slide = post.slides[index];
  if (!slide) throw new Error(`${post.slug} has no slide ${index + 1}`);
  const { width, height } = frames[frame];
  // the first slide tells people it's a carousel; inner slides carry the handle and the arrow
  const footer =
    index === 0
      ? `<div class="swipe">${SWIPE[locale]}${ARROW}</div>`
      : hasFooter(slide)
        ? `<div class="footer"><span>${HANDLE}</span>${ARROW}</div>`
        : "";
  return page(
    `${post.slug} ${index + 1}`,
    `<div class="frame ${frame} phones-${post.phones ?? "bleed"}" style="${tones[slide.tone ?? "light"]};width:${width}px;height:${height}px">
      <main class="slide ${slide.layout}">${bodyHtml(slide, locale)}${footer}</main>
    </div>`,
    styles,
  );
}

const SHEET = { scale: 0.25, gap: 24, padding: 40 };
const sheetCss = /* css */ `
  body { background: #f3f3f5; padding: ${SHEET.padding}px; color: var(--color-ink); }
  h2 { margin: 0 0 20px; font-size: 28px; font-weight: 800; }
  section + section { margin-top: 48px; }
  .row { display: flex; flex-wrap: wrap; gap: ${SHEET.gap}px; }
  figure { margin: 0; }
  figcaption { margin-top: 8px; font-size: 16px; font-weight: 600; color: var(--color-muted); }
  .cell { overflow: hidden; border-radius: 10px; background: #fff; }
  .cell > * { display: block; border: 0; transform: scale(${SHEET.scale}); transform-origin: 0 0; }
`;

export const fileName = (index: number) =>
  `${String(index + 1).padStart(2, "0")}.jpg`;

// "live" frames the slide pages (preview); "output" shows the rendered files (contact sheet)
export function sheetHtml(
  post: Post,
  locale: Locale,
  source: "live" | "output",
  sheetFrames: Frame[] = ["feed", "tiktok"],
) {
  const sections = sheetFrames.map((frame) => {
    const { width, height } = frames[frame];
    const cells = post.slides.map((_, i) => {
      const content =
        source === "live"
          ? `<iframe src="/social/slide/${post.slug}/${locale}/${frame}/${i + 1}" width="${width}" height="${height}"></iframe>`
          : `<img src="/assets/social/${post.slug}/${locale}/${frame}/${fileName(i)}?v=${Date.now()}" width="${width}" height="${height}" alt="" decoding="sync">`;
      return `<figure><div class="cell" style="width:${width * SHEET.scale}px;height:${height * SHEET.scale}px">${content}</div><figcaption>${fileName(i)}</figcaption></figure>`;
    });
    return `<section><h2>${post.slug} · ${locale} · ${frame} ${width}×${height}</h2><div class="row">${cells.join("")}</div></section>`;
  });
  return page(post.slug, sections.join(""), sheetCss);
}
