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
    // @ts-expect-error Astro 5 runs Vite 6, @tailwindcss/vite is typed against Vite 8 (gone with Astro 7)
    plugins: [tailwindcss()],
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
