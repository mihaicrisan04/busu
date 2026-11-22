// What AI agents read instead of the styled pages: /llms.txt (llmstxt.org) and
// one plain markdown timetable per line. Built from the same `Line` records as
// /orar, so both always agree.

import {
  APP_STORE_URL,
  PLAY_STORE_URL,
  pagePath,
  SITE_URL,
  TRANZY_NOTICE,
  timetablePath,
} from "../i18n";
import {
  CITY_TIME_ZONE,
  type Line,
  lineDays,
  lineTerminals,
  type ServiceDay,
} from "./transit";

// trailing slash: vercel.json redirects bare paths to it, which would turn a POST into a redirect
export const MCP_PATH = "/mcp/";

const DAY_NAMES: Record<ServiceDay, string> = {
  lv: "Monday to Friday",
  s: "Saturday",
  d: "Sunday",
};

// served by pages/orar/[line].md.ts
export const lineMarkdownPath = (line: Pick<Line, "slug">) =>
  `/orar/${line.slug}.md`;

const url = (path: string) => new URL(path, SITE_URL).href;

export function llmsTxt(lines: Line[]): string {
  const lineList = lines.map((line) => {
    const [from, to] = lineTerminals(line);
    return `- [Line ${line.shortName}](${url(lineMarkdownPath(line))}): ${line.mode}, ${from} – ${to}`;
  });
  return [
    "# Busu Cluj",
    "",
    "> Live public transport for Cluj-Napoca, Romania: every CTP bus, tram and trolleybus on a map, arrivals at your stop, and the official timetables. Free app for iPhone and Android. In Romanian and English.",
    "",
    "What riders do with the app:",
    "",
    "- See every bus, tram and trolleybus in Cluj live on the map, from real GPS positions.",
    "- Open any stop and see every vehicle on its way there: which line, how many minutes away and how many stops away. Live, not from the timetable.",
    "- Open a line to see its route and every stop on it, with the other lines that pass through each stop.",
    "- Check the full official CTP timetable of any line, for weekdays, Saturday and Sunday.",
    "- Keep favourite lines on the phone, with no account.",
    "",
    `Timetables are CTP Cluj's official ones, scraped from ctpcj.ro and checked every hour; times are departures from each line's terminals, in Cluj time (${CITY_TIME_ZONE}). Live vehicle positions come from Tranzy's open data. Each line below links to a plain markdown timetable with its stops and departures per service day (Monday to Friday, Saturday, Sunday).`,
    "",
    `For live answers, use the Busu MCP server: ${url(MCP_PATH)} (Streamable HTTP, read-only, no sign-in). \`stop_arrivals\` gives every vehicle approaching a stop, the same view as the app's stop screen; \`line_vehicles\` gives where a line's vehicles are now.`,
    "",
    "## Timetables",
    "",
    ...lineList,
    "",
    "## App",
    "",
    `- [Busu Cluj on the App Store](${APP_STORE_URL}): the iPhone app, free`,
    `- [Busu Cluj on Google Play](${PLAY_STORE_URL}): the Android app, free`,
    `- [Busu Cluj](${url(pagePath("en"))}): what the app does`,
    `- [Help](${url(pagePath("en", "help"))}): questions riders ask`,
    `- [Changelog](${url(pagePath("en", "changelog"))}): every release`,
    "",
    "## Optional",
    "",
    `- [Busu Cluj (Romanian)](${url(pagePath("ro"))})`,
    `- [All timetables (Romanian)](${url(timetablePath("ro"))})`,
    `- [All timetables (English)](${url(timetablePath("en"))})`,
    `- [Privacy](${url(pagePath("en", "privacy"))})`,
    `- [Terms](${url(pagePath("en", "terms"))})`,
    "",
    TRANZY_NOTICE,
    "",
  ].join("\n");
}

export function lineMarkdown(line: Line): string {
  const [from, to] = lineTerminals(line);
  const days = lineDays(line);
  const directions = line.directions.flatMap((direction) => [
    `## From ${direction.from} to ${direction.to}`,
    "",
    ...(direction.stops.length > 0
      ? [`Stops: ${direction.stops.map((s) => s.name).join(" → ")}`, ""]
      : []),
    ...days.flatMap((day) => {
      const times = direction.departures[day];
      return times ? [`### ${DAY_NAMES[day]}`, "", times.join(", "), ""] : [];
    }),
  ]);
  return [
    `# Line ${line.shortName}, Cluj-Napoca ${line.mode}`,
    "",
    `> ${from} – ${to}. Official CTP timetable, valid from ${line.validFrom}. Times are departures from each terminal, in Cluj time (${CITY_TIME_ZONE}); runs ${days.map((d) => DAY_NAMES[d]).join(", ")}.`,
    "",
    `- Timetable page: ${url(timetablePath("ro", line.slug))} (Romanian), ${url(timetablePath("en", line.slug))} (English)`,
    `- Official source: ${line.officialUrl}`,
    `- Live positions and arrivals: the Busu Cluj app (iPhone: ${APP_STORE_URL}, Android: ${PLAY_STORE_URL}) or the MCP server at ${url(MCP_PATH)}`,
    "",
    ...directions,
    TRANZY_NOTICE,
    "",
  ].join("\n");
}

const MCP_DESCRIPTION =
  "Live public transport for Cluj-Napoca, Romania: find lines and stops, official CTP timetables, live vehicle positions and arrival estimates at a stop.";
const MCP_TOOLS = [
  "find_line",
  "find_stop",
  "stop_arrivals",
  "line_timetable",
  "line_vehicles",
];

// Agentic Resource Discovery (agenticresourcediscovery.org, v0.91): served at
// /.well-known/ard.json, linked from every page and from robots.txt
export function ardManifest() {
  return {
    entries: [
      {
        identifier: `urn:air:${SITE_URL.hostname}:server:busu`,
        displayName: "Busu Cluj",
        type: "application/mcp-server-card+json",
        url: url("/.well-known/mcp/server-card.json"),
        description: MCP_DESCRIPTION,
        capabilities: MCP_TOOLS,
        representativeQueries: [
          "when is the next 24 at Piața Mihai Viteazu",
          "where are the buses on line 35 right now",
          "când pleacă primul tramvai 101 sâmbătă",
          "ce linii merg la Iulius Mall",
        ],
      },
    ],
  };
}

export function mcpServerCard() {
  return {
    name: "busu-cluj",
    title: "Busu Cluj",
    version: "1.0.0",
    description: MCP_DESCRIPTION,
    websiteUrl: url("/"),
    remotes: [{ type: "streamable-http", url: url(MCP_PATH) }],
    authentication: { required: false },
    capabilities: { tools: { listChanged: false } },
    tools: MCP_TOOLS,
  };
}
