// Fails when a built page ships more HTML, CSS or JS than its budget, gzipped. Run after `bun run build`.
// Usage: bun scripts/check-weight.ts
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { gzipSync } from "node:zlib";

const DIST = fileURLToPath(new URL("../dist", import.meta.url));
const PARTS = ["html", "css", "js"] as const;
type Weight = Record<(typeof PARTS)[number], number>;

// KB for the heaviest page of each kind; a page belongs to the first kind it matches
const KINDS: { name: string; pages: RegExp; budget: Weight }[] = [
  {
    name: "timetables index",
    pages: /^(orar|en\/timetables)\/index\.html$/,
    budget: { html: 16, css: 11, js: 3 },
  },
  {
    name: "line page",
    pages: /^(orar|en\/timetables)\//,
    budget: { html: 12, css: 11, js: 3.5 },
  },
  { name: "other page", pages: /./, budget: { html: 10, css: 11, js: 2 } },
];

// visit counts (src/layouts/Base.astro); any other script comes from our own build
const BEACON = "https://static.cloudflareinsights.com/beacon.min.js";

const sizes = new Map<string, number>();
const gzipped = (file: string) => {
  const size =
    sizes.get(file) ??
    gzipSync(readFileSync(join(DIST, file)), { level: 9 }).length;
  sizes.set(file, size);
  return size;
};

const withImports = (script: string, found = new Set<string>()) => {
  if (found.has(script)) return found;
  found.add(script);
  const source = readFileSync(join(DIST, script), "utf8");
  for (const [, chunk] of source.matchAll(/["'`]\.\/([\w.-]+\.js)["'`]/g))
    withImports(join(script, "..", chunk), found);
  return found;
};

const linked = (html: string, pattern: RegExp) =>
  [...html.matchAll(pattern)].map(([, path]) => path);
const total = (files: string[]) =>
  [...new Set(files)].reduce((sum, file) => sum + gzipped(file), 0) / 1024;

const weigh = (page: string): Weight => {
  const html = readFileSync(join(DIST, page), "utf8");
  const scripts = linked(html, /<script[^>]+src="\/([^"]+\.js)"/g);
  return {
    html: total([page]),
    css: total(linked(html, /<link[^>]+href="\/([^"]+\.css)"/g)),
    js: total(scripts.flatMap((script) => [...withImports(script)])),
  };
};

if (!existsSync(DIST)) {
  console.error("no dist/: run `bun run build` first");
  process.exit(2);
}

const external = (page: string) =>
  linked(
    readFileSync(join(DIST, page), "utf8"),
    /<script[^>]+src="((?:https?:)?\/\/[^"]+)"/g,
  ).filter((src) => src !== BEACON);

const weights = readdirSync(DIST, { recursive: true, encoding: "utf8" })
  .filter((file) => file.endsWith(".html"))
  .map((page) => ({
    page,
    kind: KINDS.find(({ pages }) => pages.test(page)),
    weight: weigh(page),
    external: external(page),
  }));

const foreign = new Set(weights.flatMap((entry) => entry.external));
for (const src of foreign) console.log(`✗ script from another site: ${src}`);

let failed = foreign.size > 0;
for (const kind of KINDS) {
  const pages = weights.filter((entry) => entry.kind === kind);
  if (!pages.length) {
    failed = true;
    console.log(`✗ no ${kind.name} in the build`);
  }
  for (const part of pages.length ? PARTS : []) {
    const heaviest = pages.reduce((a, b) =>
      b.weight[part] > a.weight[part] ? b : a,
    );
    const over = heaviest.weight[part] > kind.budget[part];
    failed ||= over;
    console.log(
      `${over ? "✗" : "✓"} ${kind.name} ${part}: ${heaviest.weight[part].toFixed(1)}/${kind.budget[part]} KB (${heaviest.page})`,
    );
  }
}
process.exit(failed ? 1 : 0);
