// Fails when a built page uses a character the site's font lacks: timetable names, release notes and copy.
// Run after `bun run build`. Usage: bun scripts/check-glyphs.ts
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { fontCharacters, missingCharacters } from "../src/lib/font-coverage";

const DIST = fileURLToPath(new URL("../dist", import.meta.url));
if (!existsSync(DIST)) {
  console.error("no dist/: run `bun run build` first");
  process.exit(2);
}

// characters written as &#259; or &#x103; in HTML and \u0103 in scripts; named entities
// (&nbsp; &amp; &quot;) are all Latin-1, which the font covers
const decode = (source: string) =>
  source
    .replace(/&#(\d+);/g, (_, code) => String.fromCodePoint(Number(code)))
    .replace(/&#x([\da-f]+);|\\u([\da-f]{4})/gi, (_, html, js) =>
      String.fromCodePoint(Number.parseInt(html ?? js, 16)),
    );

const files = readdirSync(DIST, { recursive: true, encoding: "utf8" }).filter(
  (file) => /\.(html|css|js)$/.test(file),
);
const pages = files.filter((file) => file.endsWith(".html"));
if (!pages.length) {
  console.error("✗ no pages in the build");
  process.exit(1);
}

const drawn = fontCharacters();
const missing = new Map<string, string>();
for (const file of files) {
  const text = decode(readFileSync(join(DIST, file), "utf8"));
  for (const char of missingCharacters(text, drawn))
    if (!missing.has(char)) missing.set(char, file);
}

for (const [char, file] of missing) {
  const code = char.codePointAt(0)?.toString(16).toUpperCase().padStart(4, "0");
  console.log(`✗ the font lacks ${char} (U+${code}), used in ${file}`);
}
if (missing.size) {
  console.log(
    "Add them to scripts/subset-font.sh and run `mise run landing:font`, or to NOT_IN_INTERN if Intern never had them",
  );
  process.exit(1);
}
console.log(`✓ the font draws every character on ${pages.length} pages`);
