// An email is written once per locale as a list of paragraphs and sent as a Resend broadcast.
// "[label](url)" in a paragraph becomes a link; the IMAGE block places the share image.

import { inLocale, type Locale, type Localized, type Text } from "../core/copy";
import { repo } from "../core/page";

export const IMAGE = Symbol("image");
export type Block = string | typeof IMAGE;

// a 1200×630 card rendered by the composer: icon, name and tagline left, two phones right
export interface ShareCard {
  tagline: Text;
  device: "iphone" | "android";
  // paths under assets/, one per phone (back, front)
  screens: [Text, Text];
}

export interface EmailImage {
  // a card the composer renders, or an image already online
  source: { card: ShareCard } | { url: Text };
  alt: Text;
  href: string;
}

export interface Email {
  slug: string;
  locales: Locale[];
  subject: Text;
  // the line inboxes show after the subject
  preview: Text;
  body: Localized<Block[]>;
  image?: EmailImage;
  footer: Text;
}

// a manifest that's missing a locale's body, or places an IMAGE it doesn't have, fails on import
export function email(e: Email) {
  for (const locale of e.locales) {
    if (inLocale(e.body, locale).includes(IMAGE)) imageOf(e);
  }
  return e;
}

export function imageOf(e: Email) {
  if (!e.image) throw new Error(`${e.slug}: IMAGE block without an image`);
  return e.image;
}

export const shareCard = (e: Email) =>
  e.image && "card" in e.image.source ? e.image.source.card : undefined;

export const sender = {
  from: "Mihai from Busu Cluj <mihai@busu-cluj.app>",
  replyTo: "mihai@busu-cluj.app",
  // Resend topic "Busu Cluj news": its unsubscribe link sits in every footer
  topicId: "c1e9cda1-918e-43db-b409-aeda1201b3f9",
};

const SITE = "https://busu-cluj.app";

// rendered cards are committed to the landing, so emails can load them from the site
const cardFile = (e: Email, locale: Locale) => `email/${e.slug}-${locale}.jpg`;
export const cardPath = (e: Email, locale: Locale) =>
  repo(`apps/landing/public/${cardFile(e, locale)}`);

export function imageUrl(e: Email, locale: Locale) {
  const source = imageOf(e).source;
  return "url" in source
    ? inLocale(source.url, locale)
    : `${SITE}/${cardFile(e, locale)}`;
}

// what render and broadcast write for review, and what the broadcast uploads
export const outputDir = (e: Email, locale: Locale) =>
  repo(`assets/email/${e.slug}/${locale}`);
