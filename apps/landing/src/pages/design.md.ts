import type { APIRoute } from "astro";
// the canonical brand contract, published as is
import design from "../../../../docs/design.md?raw";

export const GET: APIRoute = () => new Response(design);
