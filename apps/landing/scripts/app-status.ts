// Edits public/status.json, the switch behind the apps' update-required and
// maintenance screens. Never deploys: `mise run landing:deploy` ships it.
//
//   bun scripts/app-status.ts show
//   bun scripts/app-status.ts maintenance on ["ro message"] [HH:MM | ISO] [--en "en message"]
//   bun scripts/app-status.ts maintenance off
//   bun scripts/app-status.ts min-version <ios|android> <x.y.z>

import { readFileSync, writeFileSync } from "node:fs";

type Status = {
  minVersion: { ios: string; android: string };
  maintenance: {
    active: boolean;
    until: string | null;
    message: { ro: string | null; en: string | null };
  };
};

const file = new URL("../public/status.json", import.meta.url);
const zone = "Europe/Bucharest";

const read = (): Status => JSON.parse(readFileSync(file, "utf8"));

function write(status: Status) {
  writeFileSync(file, `${JSON.stringify(status, null, 2)}\n`);
  show(status);
  console.log(
    "\nNot live yet: run `mise run landing:deploy`. Apps see it within ~1 min.",
  );
}

function show(status = read()) {
  console.log(JSON.stringify(status, null, 2));
  const { maintenance } = status;
  if (maintenance.active && maintenance.until) {
    console.log(`\nback around ${clujTime(new Date(maintenance.until))} Cluj`);
  }
}

function fail(message: string): never {
  console.error(message);
  process.exit(1);
}

/** "+02:00" or "+03:00": Cluj's UTC offset at `date`. */
function clujOffset(date: Date) {
  const name = new Intl.DateTimeFormat("en-US", {
    timeZone: zone,
    timeZoneName: "longOffset",
  })
    .formatToParts(date)
    .find((part) => part.type === "timeZoneName")?.value;
  return name === "GMT" || !name ? "+00:00" : name.slice(3);
}

const clujDate = (date: Date) =>
  new Intl.DateTimeFormat("en-CA", { timeZone: zone }).format(date);

const clujTime = (date: Date) =>
  new Intl.DateTimeFormat("en-GB", {
    timeZone: zone,
    hour: "2-digit",
    minute: "2-digit",
  }).format(date);

/** "22:30" is the next 22:30 in Cluj; anything else must be a full ISO 8601 time with an offset. */
function parseUntil(input: string) {
  const now = new Date();
  if (/^\d{2}:\d{2}$/.test(input)) {
    const at = (day: Date) => {
      const local = `${clujDate(day)}T${input}:00`;
      return new Date(`${local}${clujOffset(new Date(`${local}Z`))}`);
    };
    const today = at(now);
    const until =
      today > now ? today : at(new Date(now.getTime() + 24 * 3600 * 1000));
    return `${clujDate(until)}T${input}:00${clujOffset(until)}`;
  }
  if (
    !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2})?(\.\d+)?(Z|[+-]\d{2}:\d{2})$/.test(
      input,
    )
  ) {
    fail(`until must be HH:MM or ISO 8601 with an offset, got "${input}"`);
  }
  return input;
}

function maintenance(args: string[]) {
  const status = read();
  const [state, ...rest] = args;
  if (state === "off") {
    status.maintenance = {
      active: false,
      until: null,
      message: { ro: null, en: null },
    };
    return write(status);
  }
  if (state !== "on") fail("usage: app:maintenance on|off");

  const enFlag = rest.indexOf("--en");
  const en = enFlag >= 0 ? rest[enFlag + 1] : undefined;
  if (enFlag >= 0 && !en) fail("--en needs a message");
  const [ro, until] = rest.filter(
    (_, index) => enFlag < 0 || (index !== enFlag && index !== enFlag + 1),
  );
  status.maintenance = {
    active: true,
    until: until ? parseUntil(until) : null,
    message: { ro: ro || null, en: en || null },
  };
  write(status);
}

function minVersion([platform, version]: string[]) {
  if (platform !== "ios" && platform !== "android") {
    fail("usage: app:min-version <ios|android> <x.y.z>");
  }
  if (!/^\d+\.\d+\.\d+$/.test(version ?? "")) {
    fail(`version must be x.y.z, got "${version ?? ""}"`);
  }
  const status = read();
  status.minVersion[platform] = version;
  write(status);
  console.log(
    "Only builds that ship the gate can be blocked; older ones keep running half-broken.",
  );
}

const [command, ...args] = process.argv.slice(2);
switch (command) {
  case "show":
    show();
    break;
  case "maintenance":
    maintenance(args);
    break;
  case "min-version":
    minVersion(args);
    break;
  default:
    fail("usage: app-status.ts show | maintenance on|off | min-version");
}
