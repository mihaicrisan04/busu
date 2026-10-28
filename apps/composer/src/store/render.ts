import { mkdir, readdir, rm } from "node:fs/promises";
import { join } from "node:path";
import { webkit } from "playwright";
import { assertReady, flattenPng } from "../core/render";
import { ASSETS_DIR, serve } from "../core/server";
import { promoPath, promos } from "./promo";
import { viewport } from "./promo-template";
import { storeRoutes } from "./routes";
import { fileName, locales, slides } from "./slides";
import { CANVAS, SHEET_WIDTH } from "./template";

const STORE_DIR = join(ASSETS_DIR, "app-store");

// App Store Connect requires the Dynamic Island (medium display) size; CANVAS is
// the large one. Same aspect ratio within 0.1%, so a resample is enough.
const MEDIUM = { width: 1206, height: 2622, dir: "medium" };

async function writeMedium(source: string, target: string) {
  const sips = Bun.spawnSync([
    "sips",
    "-z",
    String(MEDIUM.height),
    String(MEDIUM.width),
    source,
    "--out",
    target,
  ]);
  if (!sips.success) throw new Error(`sips failed for ${target}`);
}

const server = serve(storeRoutes);
const browser = await webkit.launch();
const page = await browser.newPage({ viewport: CANVAS, deviceScaleFactor: 1 });

try {
  for (const locale of locales) {
    const outDir = join(STORE_DIR, locale);
    const mediumDir = join(outDir, MEDIUM.dir);
    for (const name of await readdir(outDir)) {
      if (name.endsWith(".png")) await rm(join(outDir, name));
    }
    await rm(mediumDir, { recursive: true, force: true });
    await mkdir(mediumDir);

    for (const [i, slide] of slides.entries()) {
      const name = fileName(i, slide);
      await page.goto(
        new URL(`/slide/${locale}/${slide.slug}`, server.url).href,
        {
          waitUntil: "load",
        },
      );
      await assertReady(page, `${locale}/${name}`, CANVAS.width);
      await Bun.write(join(outDir, name), flattenPng(await page.screenshot()));
      await writeMedium(join(outDir, name), join(mediumDir, name));
      console.log(`  ${locale}/${name} + ${MEDIUM.dir}`);
    }

    await page.setViewportSize({ width: SHEET_WIDTH, height: 1000 });
    await page.goto(new URL(`/sheet/${locale}`, server.url).href, {
      waitUntil: "load",
    });
    await assertReady(page, `${locale}/contact-sheet.png`, CANVAS.width);
    const sheet = await page.screenshot({ fullPage: true });
    await Bun.write(join(outDir, "contact-sheet.png"), flattenPng(sheet));
    await page.setViewportSize(CANVAS);
    console.log(`  ${locale}/contact-sheet.png`);
  }

  const promoDir = join(STORE_DIR, "promo");
  await rm(promoDir, { recursive: true, force: true });
  for (const promo of promos) {
    const promoPage = await browser.newPage({
      viewport: viewport(promo),
      deviceScaleFactor: promo.scale,
    });
    for (const locale of promo.localized ? locales : locales.slice(0, 1)) {
      const name = promoPath(promo, locale);
      await promoPage.goto(
        new URL(`/promo/${promo.slug}/${locale}`, server.url).href,
        { waitUntil: "load" },
      );
      await assertReady(promoPage, `promo/${name}`, CANVAS.width);
      await Bun.write(
        join(promoDir, name),
        flattenPng(await promoPage.screenshot()),
      );
      console.log(`  promo/${name}`);
    }
    await promoPage.close();
  }
} finally {
  await browser.close();
  server.stop();
}
