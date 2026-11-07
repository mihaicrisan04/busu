import type { APIRoute } from "astro";
import { ardManifest } from "../../lib/agent-docs";

export const GET: APIRoute = () => Response.json(ardManifest());
