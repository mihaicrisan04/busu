// Every user-facing string ships in RO and EN, on every surface (AGENTS.md → "Both languages").
// Fails with the keys that miss a language. Run from the repo root: bun scripts/check-strings.ts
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

function checkAndroid(res: string) {
  const en = androidKeys(join(res, "values"));
  const ro = androidKeys(join(res, "values-ro"));
  reportMissing(en, ro, (key) => `android: "${key}" is missing from values-ro`);
  reportMissing(ro, en, (key) => `android: "${key}" is only in values-ro`);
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
checkLanding("apps/landing/src/pages");

if (problems.length) {
  console.error(problems.join("\n"));
  console.error(`\n${problems.length} string(s) miss a language`);
  process.exit(1);
}
console.log("strings: ro and en complete on ios, android and landing");
