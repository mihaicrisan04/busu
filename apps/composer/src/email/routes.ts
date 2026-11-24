import { type Locale, text } from "../core/copy";
import { html, type Routes } from "../core/server";
import { cardPath, type Email, imageOf, sender, shareCard } from "./email";
import { emails } from "./emails";
import { CARD, cardHtml, emailHtml, escapeHtml } from "./layout";

const findEmail = (slug = "") => emails.find((e) => e.slug === slug);
const isLocale = (e: Email, value = ""): value is Locale =>
  e.locales.includes(value as Locale);

const indexHtml = () =>
  `<!doctype html><meta charset="utf-8"><title>Busu emails</title><body style="font:20px system-ui;padding:40px"><h1>Emails</h1>${emails
    .map(
      (e) =>
        `<p>${e.slug}: ${e.locales.map((l) => `<a href="/email/${e.slug}/${l}">${l}</a>`).join(" · ")}</p>`,
    )
    .join("")}</body>`;

// the inbox view: sender, subject and preview line over the email, then the live share card
function previewHtml(e: Email, locale: Locale) {
  const doc = emailHtml(e, locale, `/email/image/${e.slug}/${locale}`);
  const live = shareCard(e)
    ? `<h2>Share card (live; <code>mise run email:render</code> writes the image)</h2><iframe src="/email/card/${e.slug}/${locale}" style="width:${CARD.width}px;height:${CARD.height}px;border:0;zoom:0.5"></iframe>`
    : "";
  return `<!doctype html><meta charset="utf-8"><title>${e.slug} (${locale})</title>
  <body style="font:15px system-ui;margin:0;padding:32px;background:#f2f2f7;color:#1a1a1a">
    <div style="max-width:640px;margin:0 auto">
      <div style="color:#666">${escapeHtml(sender.from)}</div>
      <div style="font-size:19px;font-weight:700;margin:4px 0">${escapeHtml(text(e.subject, locale))}</div>
      <div style="color:#666;margin-bottom:16px">${escapeHtml(text(e.preview, locale))}</div>
      <iframe srcdoc="${escapeHtml(doc)}" style="width:100%;height:1150px;border:0;border-radius:12px;background:#fff"></iframe>
      ${live}
    </div></body>`;
}

async function image(e: Email, locale: Locale) {
  const { source } = imageOf(e);
  if ("url" in source) return Response.redirect(text(source.url, locale), 302);
  const file = Bun.file(cardPath(e, locale));
  return (await file.exists()) ? new Response(file) : null;
}

export const emailRoutes: Routes = {
  email: ([first, ...rest]) => {
    if (!first) return html(indexHtml());
    if (first === "card" || first === "image") {
      const [slug, locale] = rest;
      const e = findEmail(slug);
      if (!e?.image || !isLocale(e, locale)) return null;
      if (first === "image") return image(e, locale);
      const card = shareCard(e);
      return card ? html(cardHtml(card, locale)) : null;
    }
    const e = findEmail(first);
    const locale = rest[0] ?? "ro";
    return e && isLocale(e, locale) ? html(previewHtml(e, locale)) : null;
  },
};
