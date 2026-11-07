import type { APIRoute } from "astro";
import { llmsTxt } from "../lib/agent-docs";
import { loadLines } from "../lib/transit";

export const GET: APIRoute = async ({ site }) =>
  new Response(
    llmsTxt(await loadLines(), site ?? new URL("https://busu-cluj.app")),
    {
      headers: { "Content-Type": "text/plain; charset=utf-8" },
    },
  );
