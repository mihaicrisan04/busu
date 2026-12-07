// Values that must agree across iOS, Android, the backend and the landing,
// read from their sources. Fails when they differ or a source moved.
// Run from the repo root: bun scripts/check-constants.ts
import { existsSync, readFileSync } from "node:fs";

type Read = (match: RegExpMatchArray) => string;
type Source = { file: string; pattern: RegExp; read: Read };

const ios = "apps/ios";
const kt = "apps/android/app/src/main/kotlin/com/mihaicrisan/busucluj";
const cx = "packages/backend/convex";
const hm = /\(?(\d+) \* 60(?: \+ (\d+))?\)?/.source;
const minutes = (h: string, m = "0") => Number(h) * 60 + Number(m);
const first: Read = (m) => m[1];
const clock: Read = (m) => String(minutes(m[1], m[2]));
const range: Read = (m) => `${minutes(m[1], m[2])}..${minutes(m[3], m[4])}`;
// on the service-day clock, times before the 03:00 start are the night after
const nightRange: Read = (m) =>
  [minutes(m[1], m[2]), minutes(m[3], m[4])]
    .map((value) => (value < 180 ? value + 24 * 60 : value))
    .join("..");
const ymd: Read = (m) =>
  [m[1], m[2].padStart(2, "0"), m[3].padStart(2, "0")].join("-");
const at = (file: string, pattern: string | RegExp, read = first): Source => ({
  file,
  pattern: new RegExp(pattern),
  read,
});
// `name ... = <n> * 60` in seconds (Swift), `name ... ofMinutes(<n>)` (Kotlin)
const swiftMinutes = (file: string, name: string) =>
  at(file, `${name}: TimeInterval = (\\d+) \\* 60\\b`, (m) => `${+m[1] * 60}`);
const ktMinutes = (file: string, name: string) =>
  at(
    file,
    `${name}: Duration = Duration\\.ofMinutes\\((\\d+)\\)`,
    (m) => `${+m[1] * 60}`,
  );
const msMinutes = (file: string, name: string) =>
  at(file, `${name} = (\\d+) \\* 60_000`, (m) => `${+m[1] * 60}`);

const freshness = `${ios}/Shared/Freshness.swift`;
const stationTimes = `${kt}/station/StationTimes.kt`;
const live = `${cx}/liveActivities.ts`;
const site = "apps/landing/src/site.ts";

const constants: Record<string, Source[]> = {
  "Busu+ gift end, Cluj midnight": [
    at(
      `${cx}/plus/config.ts`,
      /giftEndsAt: Date\.parse\("(\d+)-(\d+)-(\d+)T00:00:00\+02:00"\)/,
      ymd,
    ),
    at(
      `${ios}/Shared/Plus/PlusAccess.swift`,
      /DateComponents\(year: (\d+), month: (\d+), day: (\d+)\)/,
      ymd,
    ),
    at(
      `${kt}/plus/PlusAccess.kt`,
      /LocalDate\.of\((\d+), (\d+), (\d+)\)\.atStartOfDay\(City\.zone\)/,
      ymd,
    ),
  ],
  "service day start, minutes": [
    at(`${cx}/city.ts`, /serviceDayStart: "(\d+):(\d+)"/, clock),
    at(`${ios}/Shared/ServiceDay.swift`, `dayStartMinutes = ${hm}`, clock),
    at(
      `${kt}/data/model/ServiceDay.kt`,
      `SERVICE_DAY_START_MINUTES = ${hm}`,
      clock,
    ),
    at(
      "apps/landing/src/lib/service-day.ts",
      `SERVICE_DAY_START_MINUTES = ${hm}`,
      clock,
    ),
  ],
  "service hours, service-day minutes": [
    at(
      `${cx}/city.ts`,
      /serviceHours: \{ from: "(\d+):(\d+)", to: "(\d+):(\d+)" \}/,
      nightRange,
    ),
    at(`${ios}/Shared/City.swift`, `serviceHours = ${hm} \\.\\.< ${hm}`, range),
    at(
      `${kt}/data/City.kt`,
      `serviceHours: IntRange = ${hm} until ${hm}`,
      range,
    ),
  ],
  "live countdown, s": [
    swiftMinutes(freshness, "countdown"),
    ktMinutes(stationTimes, "LIVE_FOR"),
    msMinutes(live, "COUNTDOWN_MS"),
  ],
  "estimate kept, s": [
    swiftMinutes(freshness, "estimate"),
    ktMinutes(stationTimes, "ESTIMATE_FOR"),
    msMinutes(live, "ESTIMATE_MS"),
  ],
  "Live Activity stale after, s": [
    swiftMinutes(freshness, "activity"),
    at(live, /STALE_AFTER_S = (\d+);/),
  ],
  "bus and pass taken as one run, s": [
    swiftMinutes(`${ios}/Shared/StationCountdown.swift`, "sameRun"),
    ktMinutes(stationTimes, "SAME_RUN"),
  ],
  "marketing version": [
    at(`${ios}/project.yml`, /MARKETING_VERSION: ([\d.]+)/),
    at("apps/android/app/build.gradle.kts", /versionName = "([\d.]+)"/),
  ],
  "App Store ID": [
    at(site, /APP_STORE_ID = "(\d+)"/),
    at(
      `${ios}/Sources/Services/AppGate.swift`,
      /apps\.apple\.com\/app\/id(\d+)/,
    ),
  ],
  "support email": [
    at(site, /CONTACT_EMAIL = "([^"]+)"/),
    at(`${ios}/Sources/Models/AppLinks.swift`, /supportEmail = "([^"]+)"/),
    at(
      "apps/android/app/src/main/res/values/strings_settings.xml",
      /"settings_feedback_email"[^>]*>([^<]+)</,
    ),
  ],
};

const problems: string[] = [];
for (const [name, sources] of Object.entries(constants)) {
  const found = new Map<string, string>();
  for (const { file, pattern, read } of sources) {
    const text = existsSync(file) ? readFileSync(file, "utf8") : "";
    const match = text.match(pattern);
    if (match) found.set(file, read(match));
    else problems.push(`${name}: not found in ${file} (/${pattern.source}/)`);
  }
  if (new Set(found.values()).size > 1)
    problems.push(
      `${name} differs:${[...found].map(([file, value]) => `\n  ${file}: ${value}`).join("")}`,
    );
}

if (problems.length) {
  console.error(problems.join("\n"));
  process.exit(1);
}
console.log(
  `constants: ${Object.keys(constants).length} cross-app values agree`,
);
