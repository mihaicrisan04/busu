import type { Page } from "playwright";
import { PNG } from "pngjs";
import { FONT_FAMILY } from "./page";

// App Store Connect rejects screenshots with an alpha channel
export function flattenPng(buffer: Buffer) {
  const png = PNG.sync.read(buffer);
  return PNG.sync.write(png, { colorType: 2, inputHasAlpha: true });
}

// screens narrower than minScreenWidth get upscaled on the canvas, so they're flagged
export async function assertReady(
  page: Page,
  label: string,
  minScreenWidth: number,
) {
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
    if (width === 0) throw new Error(`${label}: missing image ${src}`);
    if (src?.includes("/raw/") && width < minScreenWidth)
      console.warn(`  ! ${label}: ${src} is only ${width}px wide`);
  }
}
