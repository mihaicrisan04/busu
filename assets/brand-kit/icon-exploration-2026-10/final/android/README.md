# Android bu / su identity

The Android app uses the exact original outlined bu / su paths, with flat fills.
It does not use the iOS glass renders for launcher or welcome imagery.

## Resources

- `apps/android/app/src/main/res/drawable/ic_launcher_foreground.xml`: two row
  paths, with production white/lavender or debug white/cyan resource fills.
- `drawable/ic_launcher_monochrome.xml`: both rows opaque white, for Android's
  wallpaper-tinted themed icon.
- `mipmap-anydpi-v26/ic_launcher.xml`: adaptive background/foreground/monochrome
  layers. Minimum SDK 26 needs no legacy launcher bitmap.
- `drawable/ic_busu_monochrome.xml`: the unpadded, single-colour notification
  mark; the system supplies the notification tint.
- `drawable/busu_icon.xml`: production identity for the welcome screen, with
  light/dark fills in `values/colors.xml` / `values-night/colors.xml`, clipped
  with `CircleShape` in Compose rather than an Apple-style rounded square.
- The splash screen already references the adaptive foreground and background,
  so it picks up the new mark automatically.

All drawable paths come directly from the two SVG layers in the production
Composer document. Android's 108 dp adaptive layer has a 1536-unit viewport;
the original 1024-unit artwork is translated by 256 in each axis. That maps
the source canvas to the central 72 dp without changing its proportions, and
keeps the lettering inside the central 66 dp safe circle. The system applies
its launcher mask. See [Android's adaptive-icon guidance](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive).

Production launcher: `#6D44B8` / `#FFFFFF` / `#D0C2F7`.
Debug launcher: `#0E7490` / `#FFFFFF` / `#CFFAFE`, labelled **Busu Dev**.
Launcher colours stay fixed across light/dark; themed icons use the monochrome
layer. Welcome imagery uses the same production light/dark palettes as iOS.
The Android landing uses `/icon-android.png`, a flat circular render of the
same outlined master. It does not reuse a native Apple icon render.

## Regeneration

```sh
python3 assets/brand-kit/icon-exploration-2026-10/final/export-android.py
mise run android:build
```

The Android exporter only needs Python's standard library. It reads the native
documents' palettes and SVG outlines, so future icon changes keep the platform
assets aligned. The full `export-native.py` workflow also runs this exporter.

## Verification

Debug APK: `mise run android:build` passed. Release resources were compiled via
`:app:processReleaseResources`, skipping only `:app:checkReleaseMapboxToken`
because this checkout has no token; no release APK was built or published.
All four generated vector resources preserve the selected SVG paths exactly.
Installed the debug APK on the Android 16 emulator and inspected the circular
teal bu / su launcher icon; after the Romanian override fix, its app-drawer
label is **Busu Dev**. The existing production app on the emulator was not
replaced with this debug build. The monochrome resource compiles, but a themed
home-screen appearance has not been visually verified.

The missing token causes Mapbox to throw when the app opens its map, so full
on-device onboarding verification is not claimed for this checkout.
