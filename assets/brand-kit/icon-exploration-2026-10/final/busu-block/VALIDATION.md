# Selected-source validation — 2026-10-22

The final pack preserves the original round-1 `05-busu-block`, selected by Mihai after reviewing round 2.

```text
PASS: all 18 selected layer/preview files are byte-for-byte identical to round 1.
PASS: final appearance recipe matches the original round-1 manifest.
PASS: final SVGs are path-only 1024 canvases; all 15 PNGs match independent layer recompositions.
```

SHA-256 hashes for the two foreground SVGs, 15 appearance/size PNGs, and the three-row size strip are recorded in `checksums.json`. Parsed the final SVGs to confirm full 1024 × 1024 canvases and path-only solid content. Independently recomposed Default/Dark/Mono using the saved final SVGs and `appearance.json`, rendered each at 1024/180/120/60/32, and compared every PNG pixel-for-pixel with ImageMagick; all comparisons returned zero differences.

The selected sources retain the previously verified conservative safe inset: upper row bounds 554 × 340 at (235,198); lower row bounds 530 × 265 at (247,562). The paths and all previews remain identical to the original. No round-1 or round-2 files were changed.

The guide follows Apple's published layer/canvas/appearance workflow and explicitly marks material settings as starting recommendations. No native `.icon` has been assembled or rendered in this handoff. Grid alignment, Liquid Glass, clear appearances, and system tinting remain native Composer checks.

Changes are confined to the final asset handoff and design-plan/index documentation. No app source, Xcode configuration, asset catalog, or JS/TS changed; no application build or JS check was needed for this copy-and-documentation step.
