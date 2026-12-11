// @ts-check

import sitemap from "@astrojs/sitemap";
import tailwindcss from "@tailwindcss/vite";
import { defineConfig } from "astro/config";
import retiredLines from "./integrations/retired-lines";
import routeMaps from "./integrations/route-maps";
import { SITE_URL } from "./src/site";

export default defineConfig({
  site: SITE_URL.origin,
  devToolbar: { enabled: false },
  // HTML-aware whitespace, as before Astro 7: the space between inline elements stays
  compressHTML: true,
  // only links marked data-astro-prefetch: the language switch
  prefetch: true,
  integrations: [
    sitemap({ filter: (page) => !page.endsWith("/404/") }),
    routeMaps(),
    retiredLines(),
  ],
  i18n: {
    locales: ["ro", "en"],
    defaultLocale: "ro",
    routing: {
      prefixDefaultLocale: false,
    },
  },
  vite: {
    plugins: [tailwindcss()],
    // Tailwind 4's browsers. Astro builds for esnext, and Vite's CSS minifier would
    // otherwise drop the prefixes Tailwind adds (-webkit-backdrop-filter for Safari 17)
    build: { cssTarget: ["chrome111", "firefox128", "safari16.4", "ios16.4"] },
    // worker/index.ts proxies /live.json to the backend; `astro dev` does the same
    server: {
      proxy: {
        "/live.json": {
          target: process.env.CONVEX_SITE_URL ?? "https://site.busu-cluj.app",
          changeOrigin: true,
        },
      },
    },
  },
});
