// The site is static assets. Only the paths listed in wrangler.jsonc
// (`run_worker_first`) reach this Worker; everything else is served as a file.
import { type QrContext, type QrEnv, qrRedirect } from "./qr";

const BACKEND = "https://site.busu-cluj.app";

type Env = QrEnv & {
  ASSETS: { fetch: (request: Request) => Promise<Response> };
};

// Cloudflare's own fetch option: cache the backend's answer at the edge for as
// long as its CDN-Cache-Control says
type EdgeCache = { cf?: { cacheEverything: boolean } };

function toBackend(request: Request, path: string, cache?: EdgeCache["cf"]) {
  const url = new URL(request.url);
  const init: RequestInit & EdgeCache = {
    method: request.method,
    headers: request.headers,
    body: request.body,
    redirect: "manual",
    cf: cache,
  };
  return fetch(new URL(path + url.search, BACKEND), init);
}

export default {
  fetch(request: Request, env: Env, ctx: QrContext) {
    const { pathname } = new URL(request.url);
    if (pathname === "/live.json")
      return toBackend(request, "/live.json", { cacheEverything: true });
    if (pathname === "/mcp" || pathname === "/mcp/")
      return toBackend(request, "/mcp");
    if (/^\/qr\/?$/i.test(pathname)) return qrRedirect(request, env, ctx);
    return env.ASSETS.fetch(request);
  },
};
