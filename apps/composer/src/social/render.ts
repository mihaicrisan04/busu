import { rm } from "node:fs/promises";
import { join } from "node:path";
import { webkit } from "playwright";
import { SCREEN } from "../core/page";
import { assertReady } from "../core/render";
import { ASSETS_DIR, serve } from "../core/server";
import { fileName } from "./layouts";
import {
  captionFor,
  type Frame,
  frames,
  type PlatformId,
  platforms,
  slidesFor,
} from "./post";
import { posts } from "./posts";
import { socialRoutes } from "./routes";

const JPEG_QUALITY = 90;
const only = process.env.SLUG;
const selected = only ? posts.filter((p) => p.slug === only) : posts;
if (selected.length === 0) throw new Error(`no social post with slug ${only}`);

const server = serve(socialRoutes);
const browser = await webkit.launch();
const url = (path: string) => new URL(path, server.url).href;

try {
  for (const post of selected) {
    const postDir = join(ASSETS_DIR, "social", post.slug);
    await rm(postDir, { recursive: true, force: true });

    for (const locale of post.locales) {
      const localeDir = join(postDir, locale);
      for (const frame of Object.keys(frames) as Frame[]) {
        const page = await browser.newPage({
          viewport: frames[frame],
          deviceScaleFactor: 1,
        });
        for (const i of post.slides.keys()) {
          await page.goto(
            url(`/social/slide/${post.slug}/${locale}/${frame}/${i + 1}`),
            { waitUntil: "load" },
          );
          const label = `${post.slug}/${locale}/${frame}/${fileName(i)}`;
          await assertReady(page, label, SCREEN.width / 3);
          await Bun.write(
            join(localeDir, frame, fileName(i)),
            await page.screenshot({ type: "jpeg", quality: JPEG_QUALITY }),
          );
          console.log(`  ${label}`);
        }
        await page.close();
      }

      const captions = (Object.keys(platforms) as PlatformId[]).map((id) => {
        const { label, frame } = platforms[id];
        const files = slidesFor(post, id).map(fileName).join(", ");
        return `## ${label}\n\nImages: ${frame}/ ${files}\n\n${captionFor(post, id, locale)}\n`;
      });
      await Bun.write(
        join(localeDir, "captions.md"),
        `# ${post.slug} (${locale})\n\n${captions.join("\n")}`,
      );

      const sheet = await browser.newPage({
        viewport: { width: 1400, height: 1000 },
      });
      await sheet.goto(url(`/social/sheet/${post.slug}/${locale}`), {
        waitUntil: "load",
      });
      await assertReady(sheet, `${post.slug}/${locale}/sheet.jpg`, 0);
      await Bun.write(
        join(localeDir, "sheet.jpg"),
        await sheet.screenshot({
          type: "jpeg",
          quality: JPEG_QUALITY,
          fullPage: true,
        }),
      );
      await sheet.close();
      console.log(`  ${post.slug}/${locale}/captions.md + sheet.jpg`);
    }
  }
} finally {
  await browser.close();
  server.stop();
}
