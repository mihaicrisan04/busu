// Puts the raw app captures into phone frames and writes them to public/, for both locales and platforms.
// Usage: mise run landing:screens (captures live in the shared iCloud assets/, see docs/media.md)
import { mkdir } from "node:fs/promises";
import { dirname, join } from "node:path";
import sharp from "sharp";

const ROOT = join(import.meta.dirname, "../../..");
const PUBLIC = join(ROOT, "apps/landing/public");
const CAPTURES = join(ROOT, "assets/screenshots");
const DATE = "2026-12-28";
const CARD_WIDTH = 640;

const PHONES = {
  ios: {
    bezel: join(PUBLIC, "phone-frame.png"),
    frame: { width: 823, height: 1663 },
    screen: { width: 764, height: 1640, left: 29, top: 13, radius: 112 },
    cards: {
      station: "station",
      line: "line",
      "busu-plus": "lock-screen",
      friday: "map-friday-green",
    },
  },
  android: {
    bezel: join(
      ROOT,
      "assets/landing-mocks/android-phone-modern/thin-frame/thin-frame.png",
    ),
    frame: { width: 825, height: 1760 },
    screen: { width: 769, height: 1709, left: 28, top: 26, radius: 58 },
    cards: { station: "station", line: "line", friday: "map-friday-green" },
  },
};
type Platform = keyof typeof PHONES;

async function rounded(
  file: string,
  { width, height, radius }: { width: number; height: number; radius: number },
) {
  const corners = Buffer.from(
    `<svg width="${width}" height="${height}"><rect width="100%" height="100%" rx="${radius}"/></svg>`,
  );
  return sharp(file)
    .resize(width, height, { fit: "fill" })
    .ensureAlpha()
    .composite([{ input: corners, blend: "dest-in" }])
    .png()
    .toBuffer();
}

async function framed(file: string, platform: Platform) {
  const { bezel, frame, screen } = PHONES[platform];
  return sharp({ create: { ...frame, channels: 4, background: "#0000" } })
    .composite([
      {
        input: await rounded(file, screen),
        left: screen.left,
        top: screen.top,
      },
      { input: bezel },
    ])
    .png()
    .toBuffer();
}

async function save(image: Buffer, name: string, width?: number) {
  const path = join(PUBLIC, name);
  await mkdir(dirname(path), { recursive: true });
  const sized = sharp(image).resize(width);
  await sized.clone().webp({ quality: 84 }).toFile(`${path}.webp`);
  await sized.clone().avif({ quality: 60 }).toFile(`${path}.avif`);
}

for (const locale of ["ro", "en"]) {
  const shot = (platform: Platform, name: string) =>
    join(CAPTURES, `${platform}-${locale}-${DATE}`, `${name}.png`);

  // the iPhone in the hand has its bezel as a separate layer
  await save(
    await rounded(shot("ios", "map"), PHONES.ios.screen),
    `screen-map-${locale}`,
  );
  await save(
    await framed(shot("android", "map"), "android"),
    `screen-android-${locale}`,
  );

  for (const platform of ["ios", "android"] as const)
    for (const [card, capture] of Object.entries(PHONES[platform].cards))
      await save(
        await framed(shot(platform, capture), platform),
        `screens/${platform}/${locale}/${card}`,
        CARD_WIDTH,
      );

  // the Android widget stands on its own, without a phone around it
  await save(
    await rounded(shot("android", "widget"), {
      width: 946,
      height: 588,
      radius: 98,
    }),
    `screens/android/${locale}/busu-plus`,
  );
}
