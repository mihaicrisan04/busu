import { describe, expect, test } from "vitest";
import { CITY } from "../city";
import { handleMessage } from "./protocol";
import type { Reader } from "./tools";

// Tuesday 2026-11-03, 08:30 in Cluj
const NOW = Date.parse("2026-11-03T06:30:00Z");

const route = (
  routeId: number,
  routeShortName: string,
  routeLongName: string,
  routeType = 3,
) => ({ routeId, routeShortName, routeLongName, routeType }) as never;
const stop = (stopId: number, stopName: string) =>
  ({ stopId, stopName, stopLat: 46.77, stopLon: 23.59 }) as never;

const reader = (overrides: Partial<Reader> = {}): Reader => ({
  routes: async () => [
    route(1, "24", "Str. Bucium - P-ța Mihai Viteazu"),
    route(2, "101", "Bulevardul Muncii - Str. Bucium", 0),
    route(3, "M26", "Cluj - Florești"),
  ],
  stops: async () => [
    stop(10, "Piața Mihai Viteazu Sud"),
    stop(11, "Piața Mihai Viteazu Sud"),
    stop(12, "M-Florești Cetate Pl."),
  ],
  schedules: async () =>
    [
      {
        serviceDay: "lv",
        serviceStart: "01.11.2026",
        inStopName: "Str. Bucium",
        outStopName: "P-ta M. Viteazu",
        inDepartures: ["05:30", "08:20", "09:00", "08:40", "09:00", ""],
        outDepartures: ["06:00", "08:45"],
      },
    ] as never,
  stopRoutes: async (ids) =>
    ids.map((stopId) => ({
      stopId,
      routes:
        stopId === 12
          ? [{ routeId: 3, routeShortName: "M26", routeType: 3 }]
          : [{ routeId: 1, routeShortName: "24", routeType: 3 }],
    })),
  stopArrivals: async (stopId) =>
    stopId === 10
      ? ([
          {
            routeShortName: "24",
            headsign: "Str. Bucium",
            etaMinutes: 4,
            stopsAway: 2,
            positionAt: NOW - 20_000,
          },
        ] as never)
      : [],
  liveVehicles: async () =>
    [
      {
        routeId: 1,
        label: "851",
        latitude: 46.77,
        longitude: 23.59,
        timestamp: "2026-11-03T06:29:30Z",
      },
      {
        routeId: 2,
        label: "12",
        latitude: 46.7,
        longitude: 23.5,
        timestamp: "2026-11-03T06:29:30Z",
      },
    ] as never,
  wakeRealtime: async () => false,
  now: () => NOW,
  ...overrides,
});

const call = async (name: string, args: object, read = reader()) => {
  const { response } = await handleMessage(
    {
      jsonrpc: "2.0",
      id: 1,
      method: "tools/call",
      params: { name, arguments: args },
    },
    read,
  );
  return response?.result as {
    // biome-ignore lint/suspicious/noExplicitAny: assertions dig into tool output
    structuredContent?: Record<string, any>;
    isError?: boolean;
    content: { text: string }[];
  };
};

describe("protocol", () => {
  test("initialize echoes a supported version and counts the client", async () => {
    const { response, outcome } = await handleMessage(
      {
        jsonrpc: "2.0",
        id: 0,
        method: "initialize",
        params: {
          protocolVersion: "2025-06-18",
          clientInfo: { name: "claude-ai" },
        },
      },
      reader(),
    );
    expect(response?.result).toMatchObject({
      protocolVersion: "2025-06-18",
      capabilities: { tools: {} },
      serverInfo: { name: "busu-cluj" },
    });
    expect(outcome).toEqual({ kind: "initialize", client: "claude-ai" });
  });

  test("an unknown protocol version gets the newest one", async () => {
    const { response } = await handleMessage(
      {
        jsonrpc: "2.0",
        id: 0,
        method: "initialize",
        params: { protocolVersion: "1999-01-01" },
      },
      reader(),
    );
    expect(response?.result).toMatchObject({ protocolVersion: "2025-11-25" });
  });

  test("notifications get no reply", async () => {
    const { response } = await handleMessage(
      { jsonrpc: "2.0", method: "notifications/initialized" },
      reader(),
    );
    expect(response).toBeNull();
  });

  test("tools/list names every tool as read-only", async () => {
    const { response } = await handleMessage(
      { jsonrpc: "2.0", id: 1, method: "tools/list" },
      reader(),
    );
    const tools =
      (
        response?.result as
          | { tools: { name: string; annotations: object }[] }
          | undefined
      )?.tools ?? [];
    expect(tools.map((t) => t.name)).toEqual([
      "find_line",
      "find_stop",
      "stop_arrivals",
      "line_timetable",
      "line_vehicles",
    ]);
    for (const tool of tools)
      expect(tool.annotations).toMatchObject({ readOnlyHint: true });
  });

  test("malformed params, ids and arguments are rejected, not crashed on", async () => {
    for (const message of [
      { jsonrpc: "2.0", id: 1, method: "initialize", params: null },
      { jsonrpc: "2.0", id: { nope: 1 }, method: "ping" },
    ]) {
      const { response } = await handleMessage(message, reader());
      expect(response?.error?.code).toBe(-32600);
    }
    const { response } = await handleMessage(
      {
        jsonrpc: "2.0",
        id: 1,
        method: "tools/call",
        params: { name: "find_line", arguments: "24" },
      },
      reader(),
    );
    expect(response?.error?.code).toBe(-32602);
  });

  test("unknown methods and tools are JSON-RPC errors", async () => {
    const method = await handleMessage(
      { jsonrpc: "2.0", id: 1, method: "resources/list" },
      reader(),
    );
    expect(method.response?.error?.code).toBe(-32601);
    const tool = await handleMessage(
      { jsonrpc: "2.0", id: 1, method: "tools/call", params: { name: "nope" } },
      reader(),
    );
    expect(tool.response?.error?.code).toBe(-32602);
  });

  test("a crash is a generic tool error, reported with the cause", async () => {
    const { response, outcome } = await handleMessage(
      {
        jsonrpc: "2.0",
        id: 1,
        method: "tools/call",
        params: { name: "find_line", arguments: { query: "24" } },
      },
      reader({ routes: async () => Promise.reject(new Error("db down")) }),
    );
    expect(response?.result).toMatchObject({ isError: true });
    expect(outcome).toMatchObject({
      kind: "tool",
      tool: "find_line",
      ok: false,
    });
    expect(String((outcome as { crash: unknown }).crash)).toContain("db down");
  });
});

describe("tools", () => {
  test("every answer carries the CTP attribution", async () => {
    const result = await call("find_line", { query: "24" });
    expect(result.structuredContent?.attribution).toBe(CITY.attribution);
  });

  test("find_line matches numbers without caring about case", async () => {
    const { structuredContent } = await call("find_line", { query: "m26" });
    expect(structuredContent?.lines[0]).toMatchObject({
      line: "M26",
      timetableUrl: "https://busu-cluj.app/orar/m26/",
    });
  });

  test("find_line finds lines through a stop name without diacritics", async () => {
    const { structuredContent } = await call("find_line", {
      query: "floresti cetate",
    });
    expect(
      structuredContent?.lines.map((l: { line: string }) => l.line),
    ).toEqual(["M26"]);
  });

  test("find_stop drops the metropolitan prefix", async () => {
    const { structuredContent } = await call("find_stop", {
      query: "Florești",
    });
    expect(structuredContent?.stops[0]).toMatchObject({
      stopId: 12,
      name: "Florești Cetate Pl.",
      lines: ["M26"],
    });
  });

  test("stop_arrivals covers both platforms of a stop name", async () => {
    const { structuredContent } = await call("stop_arrivals", {
      stop: "mihai viteazu",
    });
    expect(structuredContent?.stops).toHaveLength(2);
    expect(structuredContent?.stops[0].arrivals).toEqual([
      {
        line: "24",
        towards: "Str. Bucium",
        minutes: 4,
        stopsAway: 2,
        positionSecondsAgo: 20,
      },
    ]);
  });

  test("stop_arrivals says when live tracking is waking up", async () => {
    const { structuredContent } = await call(
      "stop_arrivals",
      { stop_id: 10 },
      reader({ wakeRealtime: async () => true, stopArrivals: async () => [] }),
    );
    expect(structuredContent?.summary).toMatch(/idle/);
  });

  test("line_timetable gives today's next departures in Cluj time", async () => {
    const { structuredContent } = await call("line_timetable", { line: "24" });
    expect(structuredContent?.day).toBe("Monday to Friday");
    expect(structuredContent?.directions[0]).toMatchObject({
      from: "Str. Bucium",
      next: ["08:40", "09:00"],
    });
    expect(structuredContent?.directions[1].next).toEqual(["08:45"]);
  });

  test("line_timetable for another day has no next departures", async () => {
    const { structuredContent } = await call("line_timetable", {
      line: "24",
      day: "sunday",
    });
    expect(structuredContent?.directions).toEqual([]);
    expect(structuredContent?.summary).toMatch(/runs Monday to Friday/);
  });

  test("line_vehicles keeps only the line's vehicles, with the position's age", async () => {
    const { structuredContent } = await call("line_vehicles", { line: "24" });
    expect(structuredContent?.vehicles).toEqual([
      expect.objectContaining({
        vehicle: "851",
        nearStop: "Piața Mihai Viteazu Sud",
        secondsAgo: 30,
      }),
    ]);
  });

  test("an unknown line is an input error the model can fix", async () => {
    const result = await call("line_timetable", { line: "999" });
    expect(result.isError).toBe(true);
    expect(result.content[0].text).toMatch(/find_line/);
  });
});
