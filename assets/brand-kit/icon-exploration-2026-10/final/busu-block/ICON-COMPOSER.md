# Assemble the selected bu / su icon

Mihai selected the **original round-1 `05-busu-block`** on 2026-10-22. Preserve its Black lettering, 24 px row gap, white upper row, and lavender lower row. These layers and PNGs are exact copies of that version; none of the round-2 changes apply.

## 1. Create the canvas

Open Icon Composer and create an icon for iOS/iPadOS on its **1024 × 1024** canvas. Select the canvas in the sidebar and set a **solid** default background of `#6D44B8` (sRGB). Use the background fill directly; there is no background SVG to import.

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

Enter opaque sRGB colours. The `appearance.json` file carries the same values in machine-readable form. Mono is the grayscale source for system tinting; it is not a preselected purple tint. Keep the top row brighter than the bottom row.

## 4. Start with restrained native materials

Use this **recommended starting recipe**, equally on both rows:

| Property | `01 bu` | `02 su` |
|---|---|---|
| Liquid Glass on the SVG layer | On | On |
| Specular on the group | Off | Off |
| Layer opacity | 100% | 100% |
| Blend mode | Normal | Normal |
| Added blur | None | None |
| Added shadow | None | None |

The suggested specular-off setting protects the dense rounded letters from pillowy highlights in their narrow joins. Let Composer provide native material depth; keep both rows' material settings consistent. If you later prefer specular, preview it on **both** groups together before keeping that change. Avoid chromatic shadows and extra translucency that weakens the lower row.

These material settings are a starting recommendation, not a rendered or approved native `.icon` appearance. The selected shape and flat appearance recipes are fixed; native material tuning remains to be checked in Composer.

## 5. Inspect the native result

Enable Composer's grid and compare the composition to `preview-default-1024.png` before tuning materials. The source artwork fits inside a conservative 176–848 inset; use the native grid for the final optical check.

Preview Default, Dark, Clear light, Clear dark, Tinted light, and Tinted dark. Compare against the supplied 180/120/60/32 px flat PNGs and `size-strip.png`, paying attention to the `b` counter, the separation between the `s` and `u`, and the gap between rows. Inspect clear/tinted results on both light and dark wallpapers. Adjust material properties if needed; retain the selected geometry and palette hierarchy.

## 6. Save the Composer document

After native review, save a `Busu.icon` document next to these sources. That document does not exist in this handoff yet. Keep the SVGs and flat previews as the reference originals.

Xcode integration is a separate step when requested. This handoff does not change the asset catalog, app code, or `project.yml`.

Workflow reference: Apple's [Create icons with Icon Composer](https://developer.apple.com/videos/play/wwdc2025/361/), particularly Export Layers and Icon Composer. The fill and material recipe above is specific to this Busu design.
