// Screenshots of both READMEs as GitHub shows them. Usage: bun src/readme/preview.ts <folder>
import { join } from "node:path";
import type { Locale } from "../core/copy";
import { github, READMES } from "./github";

const out = process.argv[2];
if (!out) throw new Error("usage: bun src/readme/preview.ts <folder>");

// window width → README column, as measured on github.com
const VIEWS = {
  wide: [1280, 838],
  tablet: [1012, 570],
  phone: [390, 324],
} as const;

const site = await github();
await Promise.all(
  (Object.keys(READMES) as Locale[]).flatMap((locale) =>
    Object.entries(VIEWS).flatMap(([name, [window, column]]) =>
      (["light", "dark"] as const).map(async (scheme) => {
        const page = await site.open(locale, window, column, scheme);
        await page.screenshot({
          path: join(out, `${locale}-${name}-${scheme}.png`),
          fullPage: true,
        });
        await page.close();
      }),
    ),
  ),
);
await site.close();
