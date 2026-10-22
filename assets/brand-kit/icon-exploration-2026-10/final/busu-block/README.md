# Selected icon — original bu / su

> **Status:** selected; native production/dev documents integrated · **Updated:** 2026-10-22

The winner is [round 1 / 05-busu-block](../../round-1/05-busu-block/NOTES.md), with its original proportions, SF Pro Rounded Black outlines, white `bu`, lavender `su`, and purple background. The two SVGs and all included PNGs are byte-for-byte copies of the selected round-1 files. Round-2 lettering, spacing, and colour inversions are not applied.

[Icon Composer assembly](ICON-COMPOSER.md) · [Validation](VALIDATION.md)

![Selected bu / su](preview-default-180.png)

## Import files

- [`foreground-1.svg`](foreground-1.svg): upper `bu`, 1024 × 1024 on transparency.
- [`foreground-2.svg`](foreground-2.svg): lower `su`, 1024 × 1024 on transparency.
- [`appearance.json`](appearance.json): exact canvas and row fills for Default, Dark, and Mono. Set the solid background in Composer.

Both paths are outlined and contain no font reference, baked mask, shadow, gradient, glass, or raster art. Use the full canvas and preserve the original placement.

## Previews

`preview-{default,dark,tinted}-{1024,180,120,60,32}.png` are the flat square exports. `size-strip.png` shows the three appearances, top to bottom: default, dark, tinted, at actual small sizes. These show the selected design before native material rendering.

`checksums.json` records SHA-256 hashes for all 18 copied layer/preview files. The source rounds remain intact. The native production/dev `.icon` documents are integrated in iOS, and the app/website use refreshed imagery. See [native integration notes](../NATIVE-INTEGRATION.md) for paths, verification, and further editing. This folder preserves the original flat selection.
