import type { APIRoute } from "astro";
import { ardManifest } from "../../lib/agent-docs";

export const GET: APIRoute = ({ site }) =>
  Response.json(ardManifest(site ?? new URL("https://busu-cluj.app")));
