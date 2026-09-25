import { mkdir, readdir } from "node:fs/promises";
import path from "node:path";
import sharp from "../../../../node_modules/.bun/node_modules/sharp/lib/index.js";

const root = import.meta.dirname;
const screenshotsDir = process.argv[2];
const outputDir = process.argv[3] ?? path.join(root, "previews");

if (!screenshotsDir) {
  throw new Error("usage: bun compose.mjs <screenshots-dir> [output-dir]");
}

await mkdir(outputDir, { recursive: true });

const frameWidth = 825;
const frameHeight = 1760;
const screen = { left: 28, top: 26, width: 769, height: 1709, radius: 58 };
const extractedSource = path.join(root, "sources", "thin-frame-extracted.png");
const framePath = path.join(root, "thin-frame.png");

const clearCamera = Buffer.from(`
  <svg width="44" height="44" xmlns="http://www.w3.org/2000/svg">
    <circle cx="22" cy="22" r="22" fill="white" />
  </svg>
`);

const camera = Buffer.from(`
  <svg width="30" height="30" xmlns="http://www.w3.org/2000/svg">
    <circle cx="15" cy="15" r="14.5" fill="#050507" />
    <circle cx="15" cy="15" r="8" fill="#0b0c10" />
    <circle cx="12" cy="12" r="2.5" fill="#697184" fill-opacity=".55" />
  </svg>
`);

const stretchedFrame = await sharp(extractedSource)
  .resize(974, 1870, { fit: "fill" })
  .ensureAlpha()
  .composite([{ input: clearCamera, left: 465, top: 93, blend: "dest-out" }])
  .png()
  .toBuffer();

const croppedFrame = await sharp(stretchedFrame)
  .extract({ left: 75, top: 56, width: frameWidth, height: frameHeight })
  .png()
  .toBuffer();

await sharp(croppedFrame)
  .composite([{ input: camera, left: 397, top: 44 }])
  .png()
  .toFile(framePath);

const screenMask = Buffer.from(`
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
    .composite([{ input: screenMask, blend: "dest-in" }])
    .png()
    .toBuffer();

  const output = path.join(
    outputDir,
    `${path.parse(file).name}-thin-frame.png`,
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
