import { httpRouter } from "convex/server";
import { liveJson } from "./live";
import { mcpGet, mcpPost, mcpPreflight } from "./mcp/http";
import { revenueCat } from "./plus/webhook";

const http = httpRouter();

http.route({ path: "/mcp", method: "POST", handler: mcpPost });
http.route({ path: "/mcp", method: "OPTIONS", handler: mcpPreflight });
http.route({ path: "/mcp", method: "GET", handler: mcpGet });

http.route({ path: "/live.json", method: "GET", handler: liveJson });

http.route({
  path: "/revenuecat/webhook",
  method: "POST",
  handler: revenueCat,
});

export default http;
