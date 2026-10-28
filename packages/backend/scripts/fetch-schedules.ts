// Standalone validator for the CTP Cluj schedule scrape. Self-contained (no
// Convex): discovers every line code from the public index pages, fetches the
// 3 service-day CSVs each, parses them, writes a JSON dump, and prints a
// coverage report. Use this to sanity-check the source / parser and confirm
// line codes line up with our routeShortName before running the live ingest.
//
//   bun scripts/fetch-schedules.ts
//
// The Convex ingestion (convex/ctp/schedules.ts) uses the same parser but
// discovers lines from our own `routes` table instead of these index pages.

import { mkdir, writeFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import {
  fetchSchedule,
  mapLimit,
  type ParsedSchedule,
  SERVICE_DAYS,
  type ServiceDay,
} from "../convex/ctp/lib";

const INDEX_PAGES = [
  "https://ctpcj.ro/index.php/ro/orare-linii/linii-urbane",
  "https://ctpcj.ro/index.php/ro/orare-linii/linii-metropolitane",
  "https://ctpcj.ro/index.php/ro/orare-linii/transport-noapte-urban",
];

const CONCURRENCY = 16;

// Each line page ends with calls like orar_linia("31", "LV", "TermA", "TermB").
// The first arg is the authoritative, case-correct CSV code.
const ORAR_LINIA_RE = /orar_linia\(\s*"([^"]+)"/;
const LINE_HREF_RE = /href="([^"]*\/linia-[^"#?]+)"/g;

async function fetchText(url: string): Promise<string | null> {
  try {
    const res = await fetch(url);
    return res.ok ? await res.text() : null;
  } catch {
    return null;
  }
}

async function discoverLinePages(): Promise<string[]> {
  const urls = new Set<string>();
  for (const index of INDEX_PAGES) {
    const html = await fetchText(index);
    if (!html) {
      console.warn(`! could not load index page: ${index}`);
      continue;
    }
    for (const m of html.matchAll(LINE_HREF_RE)) {
      let href = m[1];
      if (href.startsWith("/")) href = `https://ctpcj.ro${href}`;
      urls.add(href);
    }
  }
  return [...urls];
}

async function discoverCode(linePage: string): Promise<string | null> {
  const html = await fetchText(linePage);
  if (!html) return null;
  return html.match(ORAR_LINIA_RE)?.[1] ?? null;
}

type LineSchedule = {
  code: string;
  days: Partial<Record<ServiceDay, ParsedSchedule>>;
};

async function main() {
  console.log("Discovering line pages from CTP index…");
  const linePages = await discoverLinePages();
  console.log(`  ${linePages.length} line pages found`);

  const codes = (await mapLimit(linePages, CONCURRENCY, discoverCode))
    .filter((c): c is string => c !== null)
    .filter((c, i, a) => a.indexOf(c) === i)
    .sort();
  console.log(`  ${codes.length} distinct line codes: ${codes.join(", ")}\n`);

  console.log("Fetching CSVs…");
  const results = await mapLimit(codes, CONCURRENCY, async (code) => {
    const line: LineSchedule = { code, days: {} };
    for (const day of SERVICE_DAYS) {
      const result = await fetchSchedule(code, day);
      if (result.kind === "ok") line.days[day] = result.schedule;
    }
    return line;
  });

  const withAny = results.filter((r) => Object.keys(r.days).length > 0);
  const missingAll = results.filter((r) => Object.keys(r.days).length === 0);
  const count = (day: ServiceDay) => results.filter((r) => r.days[day]).length;

  console.log("\n=== Coverage ===");
  console.log(
    `lines with at least one timetable: ${withAny.length}/${results.length}`,
  );
  console.log(`  Luni-Vineri (lv): ${count("lv")}`);
  console.log(`  Sambata (s):      ${count("s")}`);
  console.log(`  Duminica (d):     ${count("d")}`);
  if (missingAll.length) {
    console.log(
      `lines with NO csv at all: ${missingAll.map((r) => r.code).join(", ")}`,
    );
  }

  const sample = withAny[0];
  if (sample) {
    const lv = sample.days.lv;
    console.log(`\n=== Sample: line ${sample.code} (lv) ===`);
    if (lv) {
      console.log(`  ${lv.routeLongName}  [valid from ${lv.serviceStart}]`);
      console.log(
        `  ${lv.inStopName} → ${lv.inDepartures.length} departures: ${lv.inDepartures.slice(0, 6).join(" ")} …`,
      );
      console.log(
        `  ${lv.outStopName} → ${lv.outDepartures.length} departures: ${lv.outDepartures.slice(0, 6).join(" ")} …`,
      );
    }
  }

  const outPath = join(
    dirname(fileURLToPath(import.meta.url)),
    "schedules.json",
  );
  await mkdir(dirname(outPath), { recursive: true });
  await writeFile(outPath, JSON.stringify(results, null, 2));
  console.log(`\nWrote ${results.length} lines → ${outPath}`);
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
