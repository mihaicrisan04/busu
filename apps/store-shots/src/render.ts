import { mkdir, readdir, rm } from "node:fs/promises";
import { join } from "node:path";
import { type Page, webkit } from "playwright";
import { PNG } from "pngjs";
import { ASSETS_DIR, serve } from "./server";
import { fileName, locales, slides } from "./slides";
import { CANVAS, FONT_FAMILY, SHEET_WIDTH } from "./template";

// App Store Connect rejects screenshots with an alpha channel
function flattenPng(buffer: Buffer) {
  const png = PNG.sync.read(buffer);
  return PNG.sync.write(png, { colorType: 2, inputHasAlpha: true });
}

async function assertReady(page: Page, label: string) {
  await page.$$eval("img", (imgs) =>
    Promise.all(imgs.map((img) => img.decode().catch(() => {}))),
  );
  await page.evaluate(
    () =>
      new Promise((done) =>
        requestAnimationFrame(() => requestAnimationFrame(done)),
      ),
  );
  const fontFaces = await page.evaluate(
    (family) =>
      document.fonts.load(`800 100px "${family}"`).then((f) => f.length),
    FONT_FAMILY,
  );
  if (fontFaces === 0)
    throw new Error(`${label}: the rounded font failed to load`);

  const images = await page.$$eval("img", (imgs) =>
    imgs.map((img) => ({
      src: img.getAttribute("src"),
      width: img.naturalWidth,
    })),
  );
  for (const { src, width } of images) {
    if (width === 0) throw new Error(`${label}: missing screen ${src}`);
    if (width < CANVAS.width)
      console.warn(`  ! ${label}: ${src} is only ${width}px wide`);
  }
}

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

const server = serve();
const browser = await webkit.launch();
const page = await browser.newPage({ viewport: CANVAS, deviceScaleFactor: 1 });

try {
  for (const locale of locales) {
    const outDir = join(ASSETS_DIR, locale);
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
      await assertReady(page, `${locale}/${name}`);
      await Bun.write(join(outDir, name), flattenPng(await page.screenshot()));
      await writeMedium(join(outDir, name), join(mediumDir, name));
      console.log(`  ${locale}/${name} + ${MEDIUM.dir}`);
    }

    await page.setViewportSize({ width: SHEET_WIDTH, height: 1000 });
    await page.goto(new URL(`/sheet/${locale}`, server.url).href, {
      waitUntil: "load",
    });
    await assertReady(page, `${locale}/contact-sheet.png`);
    const sheet = await page.screenshot({ fullPage: true });
    await Bun.write(join(outDir, "contact-sheet.png"), flattenPng(sheet));
    await page.setViewportSize(CANVAS);
    console.log(`  ${locale}/contact-sheet.png`);
  }
} finally {
  await browser.close();
  server.stop();
}
