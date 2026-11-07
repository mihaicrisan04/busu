import { httpRouter } from "convex/server";
import { mcpGet, mcpPost, mcpPreflight } from "./mcp/http";

const http = httpRouter();

http.route({ path: "/mcp", method: "POST", handler: mcpPost });
http.route({ path: "/mcp", method: "OPTIONS", handler: mcpPreflight });
http.route({ path: "/mcp", method: "GET", handler: mcpGet });

export default http;
