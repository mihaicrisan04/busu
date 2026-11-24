import { join } from "node:path";
import { webkit } from "playwright";
import { assertReady } from "../core/render";
import { serve } from "../core/server";
import { cardPath, outputDir, shareCard } from "./email";
import { emails } from "./emails";
import { CARD, emailHtml, emailText } from "./layout";
import { emailRoutes } from "./routes";

// Share cards go to the landing, committed so the email can load them from the site.
// The HTML and text go to assets/email/<slug>/<locale>/ for review; the broadcast rebuilds them.
const only = process.env.SLUG;
const selected = only ? emails.filter((e) => e.slug === only) : emails;
if (selected.length === 0) throw new Error(`no email with slug ${only}`);

const server = serve(emailRoutes);
const browser = await webkit.launch();

try {
  for (const e of selected) {
    for (const locale of e.locales) {
      if (shareCard(e)) {
        const page = await browser.newPage({ viewport: CARD });
        const url = new URL(`/email/card/${e.slug}/${locale}`, server.url);
        await page.goto(url.href, { waitUntil: "load" });
        await assertReady(page, `${e.slug}/${locale} card`, 0);
        await Bun.write(
          cardPath(e, locale),
          await page.screenshot({ type: "jpeg", quality: 90 }),
        );
        await page.close();
        console.log(`  ${cardPath(e, locale)}`);
      }
      const dir = outputDir(e, locale);
      await Bun.write(join(dir, "email.html"), emailHtml(e, locale));
      await Bun.write(join(dir, "email.txt"), emailText(e, locale));
      console.log(`  ${dir}/email.html + email.txt`);
    }
  }
} finally {
  await browser.close();
  server.stop();
}
