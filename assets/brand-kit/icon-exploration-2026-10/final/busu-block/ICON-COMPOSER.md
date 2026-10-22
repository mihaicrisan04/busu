# Edit the selected bu / su in Icon Composer

The native documents are now created and integrated into iOS:

- [Production AppIcon.icon](../../../../../apps/ios/Sources/Resources/AppIcons/AppIcon.icon)
- [Teal AppIconDev.icon](../../../../../apps/ios/Sources/Resources/AppIcons/AppIconDev.icon)

Double-click either `.icon` package in Finder to open it in Icon Composer. Keep its package directory intact; do not open only `icon.json`.

Mihai selected the **original round-1 `05-busu-block`** on 2026-10-22. Preserve its Black lettering, 24 px row gap, white upper row, and lavender lower row. These layers and PNGs are exact copies of that version; none of the round-2 changes apply.

## 1. Open the native document (or recreate it)

For normal edits, open an existing native document above. To recreate it from these source files, create an iOS/iPadOS icon on its **1024 × 1024** canvas. Select the canvas in the sidebar and set a **solid** default background of `#6D44B8` (sRGB). Use the background fill directly; there is no background SVG to import.

Keep the system's own icon mask. The source SVGs and PNGs are intentionally square and unmasked.

## 2. Import the two SVGs

Drag `foreground-1.svg` and `foreground-2.svg` into the document. Put each SVG in its own group, ordered back to front:

| Stack | Group name | SVG | Content |
|---|---|---|---|
| 1 | `01 bu` | `foreground-1.svg` | Complete upper `bu` row |
| 2 | `02 su` | `foreground-2.svg` | Complete lower `su` row |

Both SVGs include the same full 1024 canvas. Retain their imported scale and positions; do not crop to path bounds, fit each row separately, recenter each row vertically, add rotation, or change tracking. The type is already outlined, so a font installation is not needed.

Reference geometry, measured at raster bounds on the shared canvas:

| Row | Bounds (x, y, width, height) |
|---|---|
| `bu` | 235, 198, 554, 340 |
| `su` | 247, 562, 530, 265 |

The upper row ends at y=538 and the lower starts at y=562. The **24 px gap** and slightly different row widths are part of the selected artwork. Use the included default PNG as the visual placement reference.

## 3. Apply the appearance fills

Select each appearance and set the canvas and layer fills below. Use fill overrides on the existing layers; all appearances share the same geometry.

| Element | Default | Dark | Mono |
|---|---|---|---|
| Canvas | `#6D44B8` | `#131316` | `#242424` |
| `01 bu` | `#FFFFFF` | `#BCA6F0` | `#FFFFFF` |
| `02 su` | `#D0C2F7` | `#D0C2F7` | `#B8B8B8` |

Enter opaque sRGB colours. The `appearance.json` file carries the selected flat-reference values. In the installed Composer, the canvas background **cannot be edited in Mono**: the system supplies clear/tinted backgrounds. Set the two row fills in Mono and inspect both light/dark renditions; `#242424` is the neutral flat-preview/fallback background, not a required manual Mono canvas control. Keep the top row brighter than the bottom row.

The dev document uses the same geometry. Its default canvas is `#0E7490`, upper row white, lower row `#CFFAFE`; dark uses canvas `#083344`, upper row `#CFFAFE`, lower row `#A5F3FC`. Its Mono rows match production. Colour distinguishes default/dark builds; in Mono, the separate **Busu Dev** app name remains the environment cue.

## 4. Start with restrained native materials

The saved documents use this restrained recipe on both rows:

| Property | `01 bu` | `02 su` |
|---|---|---|
| Liquid Glass on the SVG layer | On | On |
| Specular on the group | Off | Off |
| Layer opacity | 100% | 100% |
| Blend mode | Normal | Normal |
| Added blur | None | None |
| Added shadow | None | None |

The suggested specular-off setting protects the dense rounded letters from pillowy highlights in their narrow joins. Let Composer provide native material depth; keep both rows' material settings consistent. If you later prefer specular, preview it on **both** groups together before keeping that change. Avoid chromatic shadows and extra translucency that weakens the lower row.

These settings have been rendered with Apple’s native exporter and the documents reopened in Composer. The shape and flat palette remain the selected originals; further visual tuning is optional. The installed Composer can preview design generations 26 and 27 independently; iOS uses its applicable native rendering.

## 5. Inspect the native result

Enable Composer's grid and compare the composition to `preview-default-1024.png` before tuning materials. The source artwork fits inside a conservative 176–848 inset; use the native grid for the final optical check.

Preview Default, Dark, Clear light, Clear dark, Tinted light, and Tinted dark. Compare against the supplied 180/120/60/32 px flat PNGs and `size-strip.png`, paying attention to the `b` counter, the separation between the `s` and `u`, and the gap between rows. Inspect clear/tinted results on both light and dark wallpapers. Adjust material properties if needed; retain the selected geometry and palette hierarchy.

## 6. Save the Composer document

Use **File → Save** (⌘S) to save the existing document. The two native packages under `apps/ios/Sources/Resources/AppIcons/` are canonical. XcodeGen already recognizes `.icon` packages under Sources as icon resources; no project.yml edit was needed. Release selects `AppIcon`, Debug selects `AppIconDev` through the existing build settings.

After editing either native document, refresh the derived previews, legacy flat catalogs, in-app identity images, Android vectors, and landing assets:

```sh
python3 assets/brand-kit/icon-exploration-2026-10/final/export-native.py
mise run ios:generate
mise run ios:build
mise run android:build
```

The script uses the `ictool` bundled inside the selected Xcode’s Icon Composer, exports design-generation-26 native previews and in-app iOS imagery, and preserves unmasked opaque legacy PNGs. Both native generations remain available from the `.icon` source. It also runs `export-android.py` for flat Android vectors and `export-web.py` for flat web assets. Web imagery deliberately excludes Composer lighting: the main icon is a rounded square, Android landing icons are circular, and SVG/PNG/ICO favicons have content-hashed links. The original flat source pack and exploration rounds remain historical references. Website deployment is a separate requested action; the current icon and design contract were deployed on 2026-10-22.

Workflow reference: Apple's [Create icons with Icon Composer](https://developer.apple.com/videos/play/wwdc2025/361/), particularly Export Layers and Icon Composer. The fill and material recipe above is specific to this Busu design.
