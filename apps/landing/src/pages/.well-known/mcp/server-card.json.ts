import type { APIRoute } from "astro";
import { mcpServerCard } from "../../../lib/agent-docs";

export const GET: APIRoute = ({ site }) =>
  Response.json(mcpServerCard(site ?? new URL("https://busu-cluj.app")));
