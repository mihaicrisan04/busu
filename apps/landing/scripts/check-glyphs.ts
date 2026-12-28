// Fails when our copy or release notes use a character the site's font lacks on a built page. One that comes
// from timetable data only warns: devices show it in their own font, and nobody's PR caused it.
// Run after `bun run build`. Usage: bun scripts/check-glyphs.ts
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { fontCharacters, uncovered } from "../src/lib/font-coverage";

const DIST = fileURLToPath(new URL("../dist", import.meta.url));
const SRC = fileURLToPath(new URL("../src", import.meta.url));
if (!existsSync(DIST)) {
  console.error("no dist/: run `bun run build` first");
  process.exit(2);
}

const read = (dir: string, wanted: RegExp) =>
  readdirSync(dir, { recursive: true, encoding: "utf8" })
    .filter((file) => wanted.test(file))
    .map((file) => ({ file, text: readFileSync(join(dir, file), "utf8") }));

const built = read(DIST, /\.(html|css|js)$/);
const pages = built.filter(({ file }) => file.endsWith(".html"));
if (!pages.length) {
  console.error("✗ no pages in the build");
  process.exit(1);
}

const { copy, data } = uncovered(
  built,
  read(SRC, /(?<!\.test)\.(astro|css|ts)$/),
  fontCharacters(),
);

const describe = ([char, file]: [string, string]) =>
  `the font lacks ${char} (U+${char.codePointAt(0)?.toString(16).toUpperCase().padStart(4, "0")}), used in ${file}`;
const warning = process.env.GITHUB_ACTIONS ? "::warning::" : "! ";
for (const entry of data)
  console.log(`${warning}${describe(entry)}, from timetable data`);
for (const entry of copy) console.log(`✗ ${describe(entry)}`);

if (copy.size || data.size)
  console.log(
    "Add them to scripts/subset-font.sh and run `mise run landing:font`, or to NOT_IN_INTERN if Intern never had them",
  );
else console.log(`✓ the font draws every character on ${pages.length} pages`);
process.exit(copy.size ? 1 : 0);
