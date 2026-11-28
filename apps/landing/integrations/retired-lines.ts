// Writes the Cloudflare `_redirects` file that sends retired lines' pages to
// the line that replaced them (src/lib/retired-lines.ts)
import { writeFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import type { AstroIntegration } from "astro";
import { redirectRules } from "../src/lib/retired-lines";

export default function retiredLines(): AstroIntegration {
  return {
    name: "busu-retired-lines",
    hooks: {
      "astro:build:done": ({ dir, logger }) => {
        const rules = redirectRules();
        writeFileSync(
          join(fileURLToPath(dir), "_redirects"),
          `${rules.join("\n")}\n`,
        );
        logger.info(`${rules.length} redirects`);
      },
    },
  };
}
