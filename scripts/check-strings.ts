// Every user-facing string ships in RO and EN, on every surface (AGENTS.md → "Both languages"),
// What's New highlights in releases/*.yml included,
// with typographic apostrophes (’) and RO contractions joined by a non-breaking hyphen (U+2011,
// "n‑ai") so they never break across lines, and an EN string both apps have reads the same
// in RO on both. Fails with the keys that don't.
// Run from the repo root: bun scripts/check-strings.ts
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { strings as landingStrings } from "../apps/landing/src/i18n";

type Localization = {
  stringUnit?: { state?: string; value?: string };
  variations?: Record<string, Record<string, Localization>>;
  substitutions?: Record<string, Localization>;
};
type CatalogEntry = {
  shouldTranslate?: boolean;
  extractionState?: string;
  localizations?: Record<string, Localization>;
};

const problems: string[] = [];
const typography: string[] = [];
const drift: string[] = [];

const straightApostrophe = /'/;
const splitContraction =
  /(?<!\p{L})(?:n|ți|să|l|m|s|mi|i|într|dintr|printr)-[a-zăâîșț]/iu;

// Android strings from before the rule; new ones must follow it.
const androidStraightApostrophes = new Set([
  "live_channel_off_body",
  "live_channel_description",
  "live_bus_lost",
  "onboarding_welcome_subtitle",
  "onboarding_location_subtitle",
  "settings_station_lines_on_map_subtitle",
  "settings_vinerea_verde_body",
  "widgets_update_failed",
]);
const androidSplitContractions = new Set([
  "widgets_update_failed",
  "live_bus_lost",
  "live_watch_ended",
  "plus_notice_failed_message",
  "status_no_favorites_title",
]);

function checkTypography(
  where: string,
  key: string,
  text: string,
  language: "en" | "ro",
  allowed: { apostrophe?: boolean; hyphen?: boolean } = {},
) {
  if (!allowed.apostrophe && straightApostrophe.test(text))
    typography.push(`${where}: "${key}" has a straight apostrophe, use ’`);
  if (language === "ro" && !allowed.hyphen && splitContraction.test(text))
    typography.push(
      `${where}: "${key}" splits "${text.match(splitContraction)?.[0]}" with a plain hyphen, use U+2011 (‑)`,
    );
}

function values(localization: Localization | undefined): string[] {
  if (!localization) return [];
  return [
    ...(localization.stringUnit?.value ? [localization.stringUnit.value] : []),
    ...Object.values(localization.substitutions ?? {}).flatMap(values),
    ...Object.values(localization.variations ?? {}).flatMap((cases) =>
      Object.values(cases).flatMap(values),
    ),
  ];
}

function reportMissing(
  keys: Iterable<string>,
  other: Set<string>,
  problem: (key: string) => string,
) {
  for (const key of keys) if (!other.has(key)) problems.push(problem(key));
}

function isTranslated(localization: Localization | undefined): boolean {
  if (!localization) return false;
  const substitutionsTranslated = Object.values(
    localization.substitutions ?? {},
  ).every(isTranslated);
  if (localization.stringUnit)
    return (
      localization.stringUnit.state === "translated" && substitutionsTranslated
    );
  return (
    substitutionsTranslated &&
    Object.values(localization.variations ?? {}).every((cases) =>
      Object.values(cases).every(isTranslated),
    )
  );
}

function checkCatalog(path: string) {
  const catalog = JSON.parse(readFileSync(path, "utf8")) as {
    strings: Record<string, CatalogEntry>;
  };
  for (const [key, entry] of Object.entries(catalog.strings)) {
    if (entry.shouldTranslate === false || entry.extractionState === "stale")
      continue;
    if (!isTranslated(entry.localizations?.ro))
      problems.push(`ios ${path}: "${key}" has no ro translation`);
    const where = `ios ${path}`;
    checkTypography(where, key, key, "en");
    for (const value of values(entry.localizations?.en))
      checkTypography(where, key, value, "en");
    for (const value of values(entry.localizations?.ro))
      checkTypography(where, key, value, "ro");
  }
}

function androidKeys(dir: string): Set<string> {
  const keys = new Set<string>();
  for (const file of readdirSync(dir).filter((name) =>
    /^strings.*\.xml$/.test(name),
  )) {
    const xml = readFileSync(join(dir, file), "utf8");
    for (const [, name, attributes] of xml.matchAll(
      /<(?:string|plurals|string-array)\s+name="([^"]+)"([^>]*)>/g,
    )) {
      if (!attributes.includes('translatable="false"')) keys.add(name);
    }
  }
  return keys;
}

// Each translatable resource's text: a string, or a plural's or array's items.
function androidTexts(dir: string): [string, string, string][] {
  const texts: [string, string, string][] = [];
  for (const file of readdirSync(dir).filter((name) =>
    /^strings.*\.xml$/.test(name),
  )) {
    const xml = readFileSync(join(dir, file), "utf8").replace(
      /<!--[\s\S]*?-->/g,
      "",
    );
    for (const [, tag, name, attributes, body] of xml.matchAll(
      /<(string|plurals|string-array)\s+name="([^"]+)"([^>]*)>([\s\S]*?)<\/\1>/g,
    )) {
      if (attributes.includes('translatable="false"')) continue;
      const items =
        tag === "string"
          ? [body]
          : [...body.matchAll(/<item[^>]*>([\s\S]*?)<\/item>/g)].map(
              ([, item]) => item,
            );
      for (const item of items) texts.push([name, item, tag]);
    }
  }
  return texts;
}

function checkAndroid(res: string) {
  const en = androidKeys(join(res, "values"));
  const ro = androidKeys(join(res, "values-ro"));
  reportMissing(en, ro, (key) => `android: "${key}" is missing from values-ro`);
  reportMissing(ro, en, (key) => `android: "${key}" is only in values-ro`);
  for (const [language, dir] of [
    ["en", "values"],
    ["ro", "values-ro"],
  ] as const) {
    for (const [key, text] of androidTexts(join(res, dir)))
      checkTypography(`android ${dir}`, key, text, language, {
        apostrophe: androidStraightApostrophes.has(key),
        hyphen: androidSplitContractions.has(key),
      });
  }
}

// A string both apps share reads the same in RO. Matched on the EN text,
// ignoring case, placeholders, typography and trailing punctuation.
function comparable(text: string): string {
  return text
    .replace(/\\(['"])/g, "$1")
    .replace(/&amp;/g, "&")
    .replace(/%(\d+\$)?(@|ll[du]|l?[dsf]|\.\d+f)/g, "%")
    .replace(/[’‘]/g, "'")
    .replace(/\u2011/g, "-")
    .replace(/[\s.!?:;…,]+$/u, "")
    .trim()
    .toLowerCase()
    .replace(/favour/g, "favor");
}

// EN text → each RO wording of it, keyed by its comparable form
function iosRomanian(path: string): Map<string, Map<string, string>> {
  const catalog = JSON.parse(readFileSync(path, "utf8")) as {
    strings: Record<string, CatalogEntry>;
  };
  const byEnglish = new Map<string, Map<string, string>>();
  for (const [key, entry] of Object.entries(catalog.strings)) {
    const ro = entry.localizations?.ro?.stringUnit?.value;
    if (!ro || entry.extractionState === "stale") continue;
    const en = comparable(entry.localizations?.en?.stringUnit?.value ?? key);
    byEnglish.set(en, (byEnglish.get(en) ?? new Map()).set(comparable(ro), ro));
  }
  return byEnglish;
}

function androidStrings(dir: string): Map<string, string> {
  return new Map(
    androidTexts(dir)
      .filter(([, , tag]) => tag === "string")
      .map(([name, text]) => [name, text]),
  );
}

function checkSameRomanian(catalog: string, res: string) {
  const ios = iosRomanian(catalog);
  const ro = androidStrings(join(res, "values-ro"));
  for (const [name, en] of androidStrings(join(res, "values"))) {
    const iosRo = ios.get(comparable(en));
    const androidRo = ro.get(name);
    if (!iosRo || androidRo === undefined || iosRo.has(comparable(androidRo)))
      continue;
    drift.push(
      `android "${name}" says "${androidRo}" in ro, ios says "${[...iosRo.values()].join('" / "')}" for "${en}"`,
    );
  }
}

// Releases shipped before the highlights followed the rule.
const releasesBeforeTheRule = new Set(["1.2.0.yml"]);

// What's New highlights show in both apps, so they follow the app rules;
// a release's store notes, play and testers text keep ASCII.
function checkHighlights(dir: string) {
  const walk = (value: unknown, path: string) => {
    if (!value || typeof value !== "object") return;
    const text = value as Record<string, unknown>;
    for (const language of ["en", "ro"] as const)
      if (typeof text[language] === "string")
        checkTypography(
          "releases",
          `${path}.${language}`,
          text[language] as string,
          language,
        );
    for (const [key, child] of Object.entries(value))
      walk(child, Array.isArray(value) ? `${path}[${key}]` : `${path}.${key}`);
  };
  for (const file of readdirSync(dir).filter(
    (name) => name.endsWith(".yml") && !releasesBeforeTheRule.has(name),
  )) {
    const release = Bun.YAML.parse(readFileSync(join(dir, file), "utf8")) as {
      highlights?: unknown;
    };
    walk(release.highlights, `${file} highlights`);
  }
}

function shape(value: unknown, path: string, out: Set<string>) {
  if (!value || typeof value !== "object") {
    out.add(path);
    return;
  }
  for (const [key, child] of Object.entries(value)) {
    shape(
      child,
      Array.isArray(value) ? `${path}[${key}]` : path ? `${path}.${key}` : key,
      out,
    );
  }
}

function checkLanding(pages: string) {
  const ro = new Set<string>();
  const en = new Set<string>();
  shape(landingStrings.ro, "", ro);
  shape(landingStrings.en, "", en);
  reportMissing(ro, en, (key) => `landing i18n: "${key}" has no en`);
  reportMissing(en, ro, (key) => `landing i18n: "${key}" has no ro`);

  // the host serves one /404.html for every path, so it speaks both languages
  const siteWide = new Set(["404.astro"]);
  const astroPages = (dir: string) =>
    new Set(
      readdirSync(dir).filter(
        (name) => name.endsWith(".astro") && !siteWide.has(name),
      ),
    );
  const roPages = astroPages(pages);
  const enPages = astroPages(join(pages, "en"));
  reportMissing(
    roPages,
    enPages,
    (page) => `landing: pages/${page} has no en/ page`,
  );
  reportMissing(
    enPages,
    roPages,
    (page) => `landing: pages/en/${page} has no ro page`,
  );
}

for (const catalog of ["Localizable", "InfoPlist"])
  checkCatalog(`apps/ios/Sources/Resources/${catalog}.xcstrings`);
checkAndroid("apps/android/app/src/main/res");
checkSameRomanian(
  "apps/ios/Sources/Resources/Localizable.xcstrings",
  "apps/android/app/src/main/res",
);
checkLanding("apps/landing/src/pages");
checkHighlights("releases");

if (problems.length || typography.length || drift.length) {
  console.error([...problems, ...drift, ...typography].join("\n"));
  if (problems.length)
    console.error(`\n${problems.length} string(s) miss a language`);
  if (drift.length)
    console.error(
      `\n${drift.length} string(s) read differently in ro on ios and android`,
    );
  if (typography.length)
    console.error(`\n${typography.length} string(s) need ’ or ‑`);
  process.exit(1);
}
console.log(
  "strings: ro and en complete on ios, android and landing, ro the same in both apps, apostrophes and hyphens typographic",
);
