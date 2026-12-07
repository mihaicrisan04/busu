// SEO report for the built timetable pages: reads dist/, checks each page's
// title and description against Google's truncation widths, flags duplicates
// and missing tags, and writes a Google-style results preview of every page.
// Run after `bun run build`: `bun scripts/seo-report.ts [out.html]`.

import { readdirSync, readFileSync, statSync, writeFileSync } from "node:fs";
import { join, relative } from "node:path";
import { fileURLToPath } from "node:url";
import { DESCRIPTION_PX, TITLE_PX, textWidth } from "../src/lib/seo";
import { SITE_URL } from "../src/site";

const DIST = fileURLToPath(new URL("../dist", import.meta.url));
const SITE = SITE_URL.origin;
const OUT =
  process.argv[2] ??
  fileURLToPath(
    new URL("../node_modules/.cache/seo-report.html", import.meta.url),
  );

const decode = (s: string) =>
  s
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">");

function pages(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) return pages(path);
    return name === "index.html" ? [path] : [];
  });
}

interface Page {
  path: string;
  title: string;
  description: string;
  h1: string;
  canonical: string;
  hreflangs: number;
  jsonLd: boolean;
  issues: string[];
}

const files = pages(DIST).filter((f) => /\/(orar|en\/timetables)\//.test(f));
const report: Page[] = files.map((file) => {
  const html = readFileSync(file, "utf8");
  const pick = (re: RegExp) => decode(html.match(re)?.[1] ?? "").trim();
  const path = `/${relative(DIST, file).replace(/index\.html$/, "")}`;
  const page: Page = {
    path,
    title: pick(/<title>([^<]*)<\/title>/),
    description: pick(/<meta name="description" content="([^"]*)"/),
    h1: pick(/<h1[^>]*>([\s\S]*?)<\/h1>/)
      .replace(/<[^>]+>/g, " ")
      .replace(/\s+/g, " "),
    canonical: pick(/<link rel="canonical" href="([^"]*)"/),
    hreflangs: (html.match(/hreflang=/g) ?? []).length,
    jsonLd: /application\/ld\+json/.test(html),
    issues: [],
  };
  const titlePx = textWidth(page.title, 20);
  const descriptionPx = textWidth(page.description, 14);
  if (!page.title) page.issues.push("no title");
  if (titlePx > TITLE_PX)
    page.issues.push(`title ~${titlePx}px, cut after ~${TITLE_PX}px`);
  if (page.description.length < 70)
    page.issues.push(`description short (${page.description.length} chars)`);
  if (descriptionPx > DESCRIPTION_PX)
    page.issues.push(
      `description ~${descriptionPx}px, cut after ~${DESCRIPTION_PX}px`,
    );
  if (/‑/.test(page.title + page.description))
    page.issues.push("non-breaking hyphen (U+2011) won't match typed queries");
  if (page.canonical !== `${SITE}${path}`)
    page.issues.push(`canonical ${page.canonical}`);
  if (page.hreflangs < 2) page.issues.push("missing hreflang pair");
  if (!page.jsonLd) page.issues.push("no JSON-LD");
  return page;
});

for (const key of ["title", "description"] as const) {
  const seen = new Map<string, string>();
  for (const page of report) {
    const other = seen.get(page[key]);
    if (other) page.issues.push(`duplicate ${key} of ${other}`);
    else seen.set(page[key], page.path);
  }
}

const withIssues = report.filter((p) => p.issues.length > 0);
const counts = new Map<string, number>();
for (const p of withIssues) {
  for (const issue of p.issues) {
    const kind = issue
      .replace(/[~\d]+px/g, "N px")
      .replace(/\(\d+ chars\)/, "")
      .replace(/ of .*/, "");
    counts.set(kind, (counts.get(kind) ?? 0) + 1);
  }
}
console.log(
  `${report.length} timetable pages, ${withIssues.length} with issues`,
);
for (const [kind, n] of counts) console.log(`  ${n}× ${kind}`);

const escapeHtml = (s: string) =>
  s.replace(/&/g, "&amp;").replace(/</g, "&lt;");
const truncate = (text: string, px: number, size: number) => {
  if (textWidth(text, size) <= px) return escapeHtml(text);
  let cut = text;
  while (cut.length > 0 && textWidth(`${cut}…`, size) > px)
    cut = cut.slice(0, -1);
  return `${escapeHtml(cut.trimEnd())} …`;
};
const crumbs = (path: string) =>
  `busu-cluj.app › ${path.split("/").filter(Boolean).join(" › ")}`;

const cards = report
  .map(
    (p) => `<article class="${p.issues.length ? "warn" : ""}">
  <div class="site"><img src="${SITE}/favicon.png" alt=""><div><b>Busu Cluj</b><span>${crumbs(p.path)}</span></div></div>
  <h3>${truncate(p.title, TITLE_PX, 20)}</h3>
  <p>${truncate(p.description, DESCRIPTION_PX, 14)}</p>
  ${p.issues.map((i) => `<em>${escapeHtml(i)}</em>`).join("")}
</article>`,
  )
  .join("\n");

writeFileSync(
  OUT,
  `<!doctype html><meta charset="utf-8"><title>Busu · Google preview</title>
<style>
body{font-family:Arial,sans-serif;margin:24px auto;max-width:652px;color:#202124}
h1{font-size:18px}article{padding:14px 0;border-bottom:1px solid #eee}
.site{display:flex;gap:10px;align-items:center;font-size:14px}.site img{width:26px;height:26px;border-radius:50%;background:#f1f3f4;padding:3px}
.site div{display:flex;flex-direction:column;line-height:1.3}.site span{color:#4d5156;font-size:12px}
h3{color:#1a0dab;font-size:20px;font-weight:400;margin:6px 0 3px;line-height:1.3}p{font-size:14px;line-height:1.58;color:#4d5156;margin:0}
em{display:block;color:#b3261e;font-size:12px;font-style:normal;margin-top:4px}
</style>
<h1>${report.length} pages · ${withIssues.length} with issues</h1>
${cards}`,
);
console.log(`preview: ${OUT}`);
