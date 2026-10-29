// Ships the route base maps the built pages actually reference: scans the
// HTML for /maps/*.webp and copies those files from the build cache.
import {
  copyFileSync,
  mkdirSync,
  readdirSync,
  readFileSync,
  statSync,
} from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import type { AstroIntegration } from "astro";
import { loadEnv } from "vite";
import { MAP_CACHE_DIR } from "../src/lib/map-images";

function htmlFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    return statSync(path).isDirectory()
      ? htmlFiles(path)
      : name.endsWith(".html")
        ? [path]
        : [];
  });
}

const MISSING_TOKEN =
  "MAPBOX_TOKEN is not set: the /orar pages build without route maps. Add it to apps/landing/.env, or on Vercel with `vercel env add MAPBOX_TOKEN <environment> --no-sensitive`.";

export default function routeMaps(): AstroIntegration {
  let missingToken = false;
  return {
    name: "busu-route-maps",
    hooks: {
      "astro:config:setup": ({ command, config }) => {
        if (command !== "build") return;
        const env = loadEnv(
          "production",
          fileURLToPath(config.root),
          "MAPBOX_",
        );
        missingToken = !env.MAPBOX_TOKEN;
        if (missingToken && process.env.VERCEL_ENV === "production")
          throw new Error(MISSING_TOKEN);
      },
      // dev: serve the cached maps straight from the build cache
      "astro:server:setup": ({ server }) => {
        server.middlewares.use("/maps", (req, res, next) => {
          const name = req.url?.slice(1).split("?")[0] ?? "";
          if (!/^[0-9a-f]{16}\.webp$/.test(name)) return next();
          res.setHeader("Content-Type", "image/webp");
          res.end(readFileSync(join(MAP_CACHE_DIR, name)));
        });
      },
      "astro:build:done": ({ dir, logger }) => {
        if (missingToken) {
          logger.warn(MISSING_TOKEN);
          if (process.env.GITHUB_ACTIONS)
            console.log(`::warning::${MISSING_TOKEN}`);
        }
        const out = fileURLToPath(dir);
        const used = new Set<string>();
        for (const file of htmlFiles(out)) {
          for (const [, name] of readFileSync(file, "utf8").matchAll(
            /\/maps\/([0-9a-f]{16}\.webp)/g,
          ))
            used.add(name);
        }
        if (used.size === 0) return;
        mkdirSync(join(out, "maps"), { recursive: true });
        for (const name of used)
          copyFileSync(join(MAP_CACHE_DIR, name), join(out, "maps", name));
        logger.info(`${used.size} route maps`);
      },
    },
  };
}
