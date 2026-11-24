// Copy is written per locale; RO is the default and EN is filled in where the piece ships in English.
export type Locale = "ro" | "en";
export type Localized<T> = { ro: T; en?: T };
export type Text = Localized<string>;

export function inLocale<T>(value: Localized<T>, locale: Locale): T {
  const out = value[locale];
  if (out === undefined)
    throw new Error(
      `missing ${locale} copy: "${String(value.ro).slice(0, 60)}"`,
    );
  return out;
}

export const text = (value: Text, locale: Locale) => inLocale(value, locale);

export const APP_STORE_URL = "https://apps.apple.com/app/id6826124052";
export const PLAY_URL =
  "https://play.google.com/store/apps/details?id=com.mihaicrisan.busucluj";
