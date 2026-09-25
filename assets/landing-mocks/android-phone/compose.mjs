import { mkdir, readdir } from "node:fs/promises";
import path from "node:path";
import sharp from "../../../node_modules/.bun/node_modules/sharp/lib/index.js";

const root = import.meta.dirname;
const screenshotsDir = process.argv[2];
const outputDir = process.argv[3] ?? path.join(root, "previews");

if (!screenshotsDir) {
  throw new Error("usage: bun compose.mjs <screenshots-dir> [output-dir]");
}

await mkdir(outputDir, { recursive: true });

const framePath = path.join(root, "pixel-style-frame.png");
const frameWidth = 725;
const frameHeight = 1486;
const screen = { left: 41, top: 31, width: 638, height: 1418, radius: 58 };

const mask = Buffer.from(`
  <svg width="${screen.width}" height="${screen.height}" xmlns="http://www.w3.org/2000/svg">
    <rect width="100%" height="100%" rx="${screen.radius}" fill="white" />
  </svg>
`);

const files = (await readdir(screenshotsDir))
  .filter((file) => /\.(png|jpe?g|webp)$/i.test(file))
  .sort();

const previews = [];

for (const file of files) {
  const screenshot = await sharp(path.join(screenshotsDir, file))
    .resize(screen.width, screen.height, { fit: "fill" })
    .ensureAlpha()
    .composite([{ input: mask, blend: "dest-in" }])
    .png()
    .toBuffer();

  const output = path.join(
    outputDir,
    `${path.parse(file).name}-pixel-style.png`,
  );

  await sharp({
    create: {
      width: frameWidth,
      height: frameHeight,
      channels: 4,
      background: { r: 0, g: 0, b: 0, alpha: 0 },
    },
  })
    .composite([
      { input: screenshot, left: screen.left, top: screen.top },
      { input: framePath, left: 0, top: 0 },
    ])
    .png()
    .toFile(output);

  previews.push(output);
}

const thumbWidth = 280;
const thumbHeight = Math.round((frameHeight / frameWidth) * thumbWidth);
const gap = 24;
const columns = 3;
const rows = Math.ceil(previews.length / columns);
const sheetWidth = columns * thumbWidth + (columns + 1) * gap;
const sheetHeight = rows * thumbHeight + (rows + 1) * gap;

const thumbnails = await Promise.all(
  previews.map(async (preview, index) => ({
    input: await sharp(preview).resize({ width: thumbWidth }).png().toBuffer(),
    left: gap + (index % columns) * (thumbWidth + gap),
    top: gap + Math.floor(index / columns) * (thumbHeight + gap),
  })),
);

await sharp({
  create: {
    width: sheetWidth,
    height: sheetHeight,
    channels: 4,
    background: "#f5f2f8",
  },
})
  .composite(thumbnails)
  .png()
  .toFile(path.join(root, "contact-sheet.png"));

console.log(`Wrote ${previews.length} previews and contact-sheet.png`);
