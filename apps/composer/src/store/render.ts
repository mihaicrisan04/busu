import { mkdir, readdir, rm } from "node:fs/promises";
import { join } from "node:path";
import { type Browser, webkit } from "playwright";
import { assertReady, flattenPng } from "../core/render";
import { ASSETS_DIR, serve } from "../core/server";
import { type Promo, promoPath, promos } from "./promo";
import { viewport } from "./promo-template";
import { storeRoutes } from "./routes";
import { fileName, locales, type Store, stores } from "./slides";
import {
  CANVAS,
  canvases,
  screenWidths,
  sheetWidth,
  slidePath,
} from "./template";

const STORE_DIR = join(ASSETS_DIR, "app-store");

// App Store Connect requires the Dynamic Island (medium display) size; CANVAS is
// the large one. Same aspect ratio within 0.1%, so a resample is enough.
const MEDIUM = { width: 1206, height: 2622, dir: "medium" };

// STORE=appstore or STORE=play renders one set (and its promo art); unset renders both
const only = process.env.STORE;
if (only && !(only in stores)) throw new Error(`unknown STORE=${only}`);
const selected = (Object.keys(stores) as Store[]).filter(
  (store) => !only || store === only,
);
const promoStore = (promo: Promo): Store =>
  promo.kind === "play" ? "play" : "appstore";

function resample(
  source: string,
  target: string,
  size: { width: number; height: number },
) {
  const sips = Bun.spawnSync([
    "sips",
    "-z",
    String(size.height),
    String(size.width),
    source,
    "--out",
    target,
  ]);
  if (!sips.success) throw new Error(`sips failed for ${target}`);
}

async function renderShots(browser: Browser, url: URL, store: Store) {
  const { slides, dir } = stores[store];
  const canvas = canvases[store];
  const page = await browser.newPage({
    viewport: canvas,
    deviceScaleFactor: 1,
  });
  const minScreenWidth = screenWidths[store];

  for (const locale of locales) {
    const outDir = join(STORE_DIR, dir, locale);
    const mediumDir = join(outDir, MEDIUM.dir);
    await mkdir(outDir, { recursive: true });
    for (const name of await readdir(outDir)) {
      if (name.endsWith(".png")) await rm(join(outDir, name));
    }
    await rm(mediumDir, { recursive: true, force: true });
    if (store === "appstore") await mkdir(mediumDir);

    for (const [i, slide] of slides.entries()) {
      const name = fileName(i, slide);
      const target = join(outDir, name);
      await page.goto(new URL(slidePath(store, locale, slide.slug), url).href, {
        waitUntil: "load",
      });
      await assertReady(page, `${store}/${locale}/${name}`, minScreenWidth);
      await Bun.write(target, flattenPng(await page.screenshot()));
      if (canvas.output) resample(target, target, canvas.output);
      if (store === "appstore") resample(target, join(mediumDir, name), MEDIUM);
      console.log(`  ${join(dir, locale, name)}`);
    }

    await page.setViewportSize({ width: sheetWidth(store), height: 1000 });
    await page.goto(
      new URL(`${store === "play" ? "/play" : ""}/sheet/${locale}`, url).href,
      { waitUntil: "load" },
    );
    await assertReady(page, `${store}/${locale}/contact-sheet.png`, 0);
    const sheet = await page.screenshot({ fullPage: true });
    await Bun.write(join(outDir, "contact-sheet.png"), flattenPng(sheet));
    await page.setViewportSize(canvas);
    console.log(`  ${join(dir, locale, "contact-sheet.png")}`);
  }
  await page.close();
}

async function renderPromos(browser: Browser, url: URL) {
  const selectedPromos = promos.filter((p) => selected.includes(promoStore(p)));
  const promoDir = join(STORE_DIR, "promo");
  for (const kind of new Set(selectedPromos.map((p) => p.kind))) {
    await rm(join(promoDir, kind), { recursive: true, force: true });
  }
  for (const promo of selectedPromos) {
    const promoPage = await browser.newPage({
      viewport: viewport(promo),
      deviceScaleFactor: promo.scale,
    });
    for (const locale of promo.localized ? locales : locales.slice(0, 1)) {
      const name = promoPath(promo, locale);
      await promoPage.goto(
        new URL(`/promo/${promo.slug}/${locale}`, url).href,
        { waitUntil: "load" },
      );
      await assertReady(promoPage, `promo/${name}`, CANVAS.width);
      const png = await promoPage.screenshot();
      await Bun.write(
        join(promoDir, name),
        promo.alpha ? png : flattenPng(png),
      );
      console.log(`  promo/${name}`);
    }
    await promoPage.close();
  }
}

const server = serve(storeRoutes);
const browser = await webkit.launch();
try {
  for (const store of selected) await renderShots(browser, server.url, store);
  await renderPromos(browser, server.url);
} finally {
  await browser.close();
  server.stop();
}
