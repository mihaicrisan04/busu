import type { APIRoute } from "astro";
import { mcpServerCard } from "../../../lib/agent-docs";

export const GET: APIRoute = () => Response.json(mcpServerCard());
