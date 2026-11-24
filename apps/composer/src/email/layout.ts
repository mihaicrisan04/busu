import { inLocale, type Locale, text } from "../core/copy";
import { page, phone, toHtml } from "../core/page";
import { type Email, IMAGE, imageOf, imageUrl, type ShareCard } from "./email";

const LINK_COLOR = "#5b3cc4";
const LINK = /\[([^\]]+)\]\(([^)\s]+)\)/g;

// the same escaping the October emails went out with (Python's html.escape)
export const escapeHtml = (value: string) =>
  value
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#x27;");

function paragraphHtml(source: string) {
  let out = "";
  let last = 0;
  for (const match of source.matchAll(LINK)) {
    const [whole, label, href] = match;
    out += escapeHtml(source.slice(last, match.index));
    out += `<a href="${escapeHtml(href)}" style="color:${LINK_COLOR}">${escapeHtml(label)}</a>`;
    last = match.index + whole.length;
  }
  return `<p style="margin:0 0 16px">${out}${escapeHtml(source.slice(last))}</p>`;
}

const paragraphText = (source: string) =>
  source.replace(LINK, (_, label, href) => `${label} (${href})`);

// src: where the image loads from; the preview passes its local route
export function emailHtml(e: Email, locale: Locale, src?: string) {
  const parts = inLocale(e.body, locale).map((block) => {
    if (block !== IMAGE) return paragraphHtml(block);
    const image = imageOf(e);
    return `<p style="margin:0 0 24px"><a href="${escapeHtml(image.href)}"><img src="${escapeHtml(src ?? imageUrl(e, locale))}" width="560" alt="${escapeHtml(text(image.alt, locale))}" style="display:block;width:100%;max-width:560px;height:auto;border:0;border-radius:12px"></a></p>`;
  });
  const footer = `<p style="margin:32px 0 0;font-size:13px;color:#888">${escapeHtml(text(e.footer, locale))} <a href="{{{RESEND_UNSUBSCRIBE_URL}}}" style="color:#888">${UNSUBSCRIBE[locale]}</a></p>`;
  return `<!doctype html><html lang="${locale}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width"></head><body style="margin:0;padding:24px 16px;background:#fff"><div style="max-width:560px;margin:0 auto;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:16px;line-height:1.55;color:#1a1a1a">${parts.join("")}${footer}</div></body></html>`;
}

const UNSUBSCRIBE: Record<Locale, string> = {
  ro: "Dezabonare",
  en: "Unsubscribe",
};

export function emailText(e: Email, locale: Locale) {
  const parts = inLocale(e.body, locale).map((block) =>
    block === IMAGE
      ? `[${text(imageOf(e).alt, locale)}]`
      : paragraphText(block),
  );
  return `${parts.join("\n\n")}\n\n${text(e.footer, locale)} ${UNSUBSCRIBE[locale]}: {{{RESEND_UNSUBSCRIBE_URL}}}\n`;
}

// ---- the share card, 1200 × 630, the look of the site's og image ----

export const CARD = { width: 1200, height: 630 };

const cardCss = /* css */ `
  body { width: ${CARD.width}px; height: ${CARD.height}px; overflow: hidden; position: relative; background: var(--color-mist); color: var(--color-ink); }
  .copy { position: absolute; left: 84px; top: 0; bottom: 0; display: flex; flex-direction: column; justify-content: center; }
  .icon { width: 140px; height: 140px; border-radius: 32px; display: block; margin-bottom: 34px; }
  h1 { margin: 0; font-size: 76px; font-weight: 800; letter-spacing: -0.02em; line-height: 1; }
  p { margin: 26px 0 0; font-size: 34px; font-weight: 500; line-height: 1.2; color: #3d3848; }
  .phone { --width: 350px; }
  .back { left: 600px; top: 62px; }
  .front { left: 902px; top: 146px; }
`;

export function cardHtml(card: ShareCard, locale: Locale) {
  const android = card.device === "android";
  const [back, front] = card.screens.map((s) => text(s, locale));
  return page(
    "share card",
    `${phone(back, android ? "android back" : "back", android ? "camera" : "island")}
    ${phone(front, android ? "android front" : "front", android ? "camera" : "island")}
    <div class="copy"><img class="icon" src="/brand/icon.png" alt=""><h1>Busu Cluj</h1><p>${toHtml(text(card.tagline, locale))}</p></div>`,
    cardCss,
  );
}
