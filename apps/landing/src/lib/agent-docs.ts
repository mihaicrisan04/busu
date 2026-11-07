// What AI agents read instead of the styled pages: /llms.txt (llmstxt.org) and
// one plain markdown timetable per line. Built from the same `Line` records as
// /orar, so both always agree.

import { APP_STORE_URL, pagePath, timetablePath } from "../i18n";
import {
  CITY_TIME_ZONE,
  type Line,
  lineDays,
  lineTerminals,
  type ServiceDay,
} from "./transit";

// trailing slash: vercel.json redirects bare paths to it, which would turn a POST into a redirect
export const MCP_PATH = "/mcp/";

// CTP Cluj's special terms require this exact notice wherever the data goes
const ATTRIBUTION =
  "Copyright © Romania, 2023, Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA. All rights reserved.";

const DAY_NAMES: Record<ServiceDay, string> = {
  lv: "Monday to Friday",
  s: "Saturday",
  d: "Sunday",
};

const MODE_NAMES = {
  bus: "bus",
  tram: "tram",
  trolleybus: "trolleybus",
} as const;

export const lineMarkdownPath = (line: Pick<Line, "slug">) =>
  `${timetablePath("ro", line.slug).slice(0, -1)}.md`;

const url = (path: string, site: URL) => new URL(path, site).href;

export function llmsTxt(lines: Line[], site: URL): string {
  const lineList = lines.map((line) => {
    const [from, to] = lineTerminals(line);
    return `- [Line ${line.shortName}](${url(lineMarkdownPath(line), site)}): ${MODE_NAMES[line.mode]}, ${from} – ${to}`;
  });
  return [
    "# Busu Cluj",
    "",
    "> Live public transport for Cluj-Napoca, Romania: every CTP bus, tram and trolleybus on a map, arrivals at your stop, and the official timetables. Free app for iPhone, Android coming soon. In Romanian and English.",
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
    `For live answers, use the Busu MCP server: ${url(MCP_PATH, site)} (Streamable HTTP, read-only, no sign-in). \`stop_arrivals\` gives every vehicle approaching a stop, the same view as the app's stop screen; \`line_vehicles\` gives where a line's vehicles are now.`,
    "",
    "## Timetables",
    "",
    ...lineList,
    "",
    "## App",
    "",
    `- [Busu Cluj on the App Store](${APP_STORE_URL}): the iPhone app, free`,
    `- [Busu Cluj](${url(pagePath("en"), site)}): what the app does`,
    `- [Help](${url(pagePath("en", "help"), site)}): questions riders ask`,
    `- [Changelog](${url(pagePath("en", "changelog"), site)}): every release`,
    "",
    "## Optional",
    "",
    `- [Busu Cluj (Romanian)](${url(pagePath("ro"), site)})`,
    `- [All timetables (Romanian)](${url(timetablePath("ro"), site)})`,
    `- [All timetables (English)](${url(timetablePath("en"), site)})`,
    `- [Privacy](${url(pagePath("en", "privacy"), site)})`,
    `- [Terms](${url(pagePath("en", "terms"), site)})`,
    "",
    ATTRIBUTION,
    "",
  ].join("\n");
}

export function lineMarkdown(line: Line, site: URL): string {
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
    `# Line ${line.shortName}, Cluj-Napoca ${MODE_NAMES[line.mode]}`,
    "",
    `> ${from} – ${to}. Official CTP timetable, valid from ${line.validFrom}. Times are departures from each terminal, in Cluj time (${CITY_TIME_ZONE}); runs ${days.map((d) => DAY_NAMES[d]).join(", ")}.`,
    "",
    `- Timetable page: ${url(timetablePath("ro", line.slug), site)} (Romanian), ${url(timetablePath("en", line.slug), site)} (English)`,
    `- Official source: ${line.officialUrl}`,
    `- Live positions and arrivals: the Busu Cluj app (${APP_STORE_URL}) or the MCP server at ${url(MCP_PATH, site)}`,
    "",
    ...directions,
    ATTRIBUTION,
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
export function ardManifest(site: URL) {
  return {
    entries: [
      {
        identifier: `urn:air:${site.hostname}:server:busu`,
        displayName: "Busu Cluj",
        type: "application/mcp-server-card+json",
        url: url("/.well-known/mcp/server-card.json", site),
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

export function mcpServerCard(site: URL) {
  return {
    name: "busu-cluj",
    title: "Busu Cluj",
    version: "1.0.0",
    description: MCP_DESCRIPTION,
    websiteUrl: url("/", site),
    remotes: [{ type: "streamable-http", url: url(MCP_PATH, site) }],
    authentication: { required: false },
    capabilities: { tools: { listChanged: false } },
    tools: MCP_TOOLS,
  };
}
