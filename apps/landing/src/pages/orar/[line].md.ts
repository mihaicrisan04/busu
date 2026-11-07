import type { APIRoute, GetStaticPaths } from "astro";
import { lineMarkdown } from "../../lib/agent-docs";
import { type Line, loadLines } from "../../lib/transit";

export const getStaticPaths: GetStaticPaths = async () =>
  (await loadLines()).map((line) => ({
    params: { line: line.slug },
    props: { line },
  }));

export const GET: APIRoute = ({ props, site }) =>
  new Response(
    lineMarkdown(props.line as Line, site ?? new URL("https://busu-cluj.app")),
    {
      headers: { "Content-Type": "text/markdown; charset=utf-8" },
    },
  );
