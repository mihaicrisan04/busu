import type { APIRoute } from "astro";
import { llmsTxt } from "../lib/agent-docs";
import { loadLines } from "../lib/transit";

export const GET: APIRoute = async () =>
  new Response(llmsTxt(await loadLines()));
