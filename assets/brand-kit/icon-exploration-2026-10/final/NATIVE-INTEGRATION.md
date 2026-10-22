# Native bu / su integration

> **Status:** iOS and Android integrated; landing deployed · **Updated:** 2026-10-22

The production icon keeps the exact selected round-1 lettering and white/lavender palette. Mihai confirmed teal for the dev environment. Both use two outlined row layers on their original 1024 canvas.

Mihai subsequently confirmed **keep native iPhone glass; flatten web and
Android**. The current [web assets](WEB-ICONS.md) are flat, with a circular
Android presentation and complete SVG/PNG/ICO favicons. The corrected landing
deployment is `dpl_HKsQXb6fWpm9dyisXts2SpAVNvx7` (2026-10-22).

## Open and edit

- [Production AppIcon.icon](../../../../apps/ios/Sources/Resources/AppIcons/AppIcon.icon)
- [Development AppIconDev.icon](../../../../apps/ios/Sources/Resources/AppIcons/AppIconDev.icon)
- [Step-by-step Composer guide](busu-block/ICON-COMPOSER.md)

Double-click the `.icon` package in Finder to open it in Icon Composer. Select `01 bu` or `02 su` in the sidebar to adjust group materials, or select its `bu`/`su` image layer to adjust fills. Use Default/Dark/Mono at the lower right, and the 26/27 controls in the top toolbar to compare native design generations. Save with ⌘S. The installed Composer does not let you directly edit the Mono canvas background; inspect its derived light/dark renditions.

The documents were bootstrapped in Composer by importing the two SVGs into separate groups and saving the package. Exact sRGB fill/appearance values were then set in the package JSON, and both documents reopened in Composer. Apple's bundled `ictool` exported all six native renditions successfully. Group settings: Liquid Glass enabled, specular disabled, no blur, zero added shadow, no translucency. The source artwork has no baked effects.

| Appearance | Production canvas / bu / su | Development canvas / bu / su |
|---|---|---|
| Default | `#6D44B8` / `#FFFFFF` / `#D0C2F7` | `#0E7490` / `#FFFFFF` / `#CFFAFE` |
| Dark | `#131316` / `#BCA6F0` / `#D0C2F7` | `#083344` / `#CFFAFE` / `#A5F3FC` |
| Mono rows | `#FFFFFF` / `#B8B8B8` | `#FFFFFF` / `#B8B8B8` |

The dev version intentionally retains the same lettering without a DEV badge. Default/dark colours distinguish it; Mono has the same silhouette, with the separate **Busu Dev** display name as the environment cue.

## What is integrated

- [Native preview sheet](native/review.html) shows the exported production/dev appearances.
- XcodeGen recognizes both packages as `wrapper.icon` resources under `Sources`. The existing Release `AppIcon` / Debug `AppIconDev` settings already select them correctly; `project.yml` needed no change.
- Both legacy asset-catalog icon families now contain the new opaque, square default/dark/tinted PNGs. They preserve minimum-iOS compatibility alongside the native documents.
- `BusuIcon.imageset` uses production native default/dark renders for onboarding and other identity placements. Verified the welcome screen with the new mark in both light and dark simulator appearances; restored the original dark appearance afterward, and used Skip to return onboarding to its original completed state.
- The landing uses flat renders from the outlined master, without Composer lighting or CSS edge/shadow effects. `/icon.png` is a rounded square for main pages; `/icon-android.png` is circular across the Android landing's hero/navigation/footer. SVG/PNG/ICO favicons, an opaque apple-touch icon and both RO/EN social cards use flat artwork. Favicon/touch links include content hashes to refresh cached art.
- [Android](android/README.md) uses flat VectorDrawables from the same SVG paths: adaptive launcher/splash, monochrome themed and notification marks, and production light/dark welcome imagery with a circular Compose clip. Debug overrides the launcher palette to teal; both default and Romanian labels say **Busu Dev**. Launcher masks and themed colours belong to Android, not the source art.
- The canonical `docs/design.md`, its publicly served copy, the iOS design guide and brand indexes now document the selected identity and platform rules. Historical F feature artwork remains clearly labelled as supporting/archive material.
- The original flat source selection, checksums, and both exploration rounds remain intact. `native/` holds 36 native PNG exports: default/dark/tinted at five sizes plus ClearLight/ClearDark/TintedLight at 1024 for each environment. The native tinted export is a system-tint example; the legacy tinted source PNG remains strictly grayscale. Static exports use design generation 26, matching the verified iOS 26.5 runtime.
- `website-source/` preserves the original two social-card compositions as generator inputs, avoiding repeated JPEG recompression. The export script replaces only their icon region and retains the existing copy/phone imagery.

Regenerate derived assets after changing a native document:

```sh
python3 assets/brand-kit/icon-exploration-2026-10/final/export-native.py
mise run ios:generate
mise run ios:build
mise run android:build
```

The script uses the `ictool` executable bundled **inside Icon Composer**, which has a different CLI from `xcrun ictool` in this Xcode installation. Native PNG exports retain the system mask; legacy/touch PNGs are opaque squares. It calls `export-android.py` (Python standard library only) and `export-web.py` (Python, rsvg-convert and ImageMagick). Either exporter can run independently. The web exporter renders flat vectors directly, never from a lit native PNG, and preserves social-card composition from its original inputs. Website deployment remains an explicit requested action after regeneration.

## Verification

- Confirmed both native packages reopen in Composer, each with two layers in two groups. Inspected Default/Dark/Mono and exported Default/Dark/TintedDark/ClearLight/ClearDark/TintedLight for both.
- Verified all four packaged SVGs match the selected source SVGs byte-for-byte, and the original selected-source checksums still match.
- `mise run ios:generate`: both files appear as `wrapper.icon` resources in the generated project.
- `mise run ios:build`: **Build Succeeded**, including the final refresh of all images.
- Release simulator build, explicitly targeting arm64 with `ARCHS=arm64 ONLY_ACTIVE_ARCH=YES CODE_SIGNING_ALLOWED=NO`: **Build Succeeded**. The initial all-architecture Release attempt failed on existing Convex Rust FFI symbols for x86_64; no architecture or dependency settings were changed in the project.
- Installed and launched Debug and Release on iPhone 17 Pro / iOS 26.5. Verified both home-screen icons and separate bundle identities: `com.mihaicrisan.busucluj.dev` / `AppIconDev`, `com.mihaicrisan.busucluj` / `AppIcon`. Compiled legacy icon PNGs also show the new lettering. An iOS 18 runtime was not available, so older-runtime behavior is not claimed as tested.
- Built a signed Debug **iphoneos** binary using the existing development identity, verified its signature, installed it on Mihai's physical **iPhone 13 / iOS 27.0.1**, and confirmed it launched and remained running. Its bundle selects `AppIconDev`; both native documents are inputs to asset compilation. No signing settings were added to the repository.
- `mise run android:build`: **BUILD SUCCESSFUL**. Production resources also passed `:app:processReleaseResources -x :app:checkReleaseMapboxToken`; this resource-only check skips the missing-token gate and does not produce a release APK. The new teal circular launcher icon was inspected on Android 16. This checkout has no Mapbox token, and the existing map initialization throws on app launch, so full Android welcome-flow runtime verification is not claimed.
- Verified local RO/EN landing and Android landing pages at desktop (1280) and mobile (402) widths: the new hero/shared icon renders, no horizontal overflow; footer loads after scrolling. Verified icon/favicon/touch and both social cards decode with HTTP 200 at their expected dimensions.
- Landing production build: **10 pages built**, complete.
- `mise run check`: Biome passes (**55 files, no fixes**); the current uncached landing typecheck fails in unchanged `astro.config.mjs:16`, where `@tailwindcss/vite@4.3.2` resolves Vite 8 plugin types against Astro 5's Vite 6 types. The config, package manifests and lockfile were not changed by this task. Dependency alignment is a separate issue; the icon update does not claim a clean full-repo check.
- T3 browser snapshots timed out twice; used an isolated agent-browser session for local visual checks, then closed it. Icon Composer was driven through the use-my-computer skill, using the bundled Computer Use skill and `@oai/sky`.

## Initial production landing deployment — 2026-10-22

Mihai explicitly authorized redeployment after the iPhone installation. Ran
`mise run landing:deploy` from this checkout against the existing
`mihai-crisans-projects/busu-cluj` Vercel project. Deployment
[`dpl_8hy9QtUCUdAKYi1DtXkwkuKiTfxM`](https://vercel.com/mihai-crisans-projects/busu-cluj/8hy9QtUCUdAKYi1DtXkwkuKiTfxM)
is **READY**, serving [busu-cluj.app](https://busu-cluj.app) /
[www.busu-cluj.app](https://www.busu-cluj.app). The immutable deployment URL is
`https://busu-cluj-eqxa6dbmg-mihai-crisans-projects.vercel.app`.

Vercel used the explicit `bun install` / `bun run build` commands in
`apps/landing/vercel.json`. Local `.env*` files are excluded from uploads by
`.vercelignore`; credential contents were not inspected. The CLI linked this
worktree to the existing project using ignored `.vercel` metadata.

Downloaded the live `icon.png`, `favicon.png`, `apple-touch-icon.png`, both
social cards and `design.md`: all returned **HTTP 200** and matched their local
files byte-for-byte. RO/EN main and Android landing pages returned **HTTP 200**
and reference the shared icon. Browser checks confirmed decoded 512 px icons,
correct locale social-image URLs and no horizontal overflow at 1280 px on the
main landing and 402 px across all four pages. The lazy footer icon loaded
after scrolling. Two live T3 snapshots timed out with
`Preview automation snapshot timed out after 15000ms.`; used a separate
headless agent-browser session for these checks and closed it afterward. The
live design document includes the canonical bu / su identity rules.

No Play Store publication, git push or PR was performed. Implementation changes
belong to the icon exploration branch.

## Flat web and circular Android correction — 2026-10-22

The initial website export reused the native Apple render and omitted
`favicon.ico`. Mihai rejected the baked lit edges, asked for an Android-style
circular presentation and explicitly kept native iPhone glass.

Added the separate `export-web.py` workflow: rounded-square main icon, circular
Android icon, SVG/PNG/ICO favicons, opaque touch icon and flat social-card icon
placements. Removed the CSS icon rim/shadow. Android landing hero, navigation
and footer all use `/icon-android.png`; Android welcome uses `CircleShape`.
The original source lettering and iPhone Composer documents are unchanged.

- Landing build: **10 pages built**. Android debug build: **BUILD SUCCESSFUL**;
  installed the updated debug APK on the existing emulator. The known missing
  Mapbox token still prevents a full app/welcome runtime check.
- `mise run check`: Biome passes **56 files**; Astro reports only the existing
  `astro.config.mjs:16` Vite/Tailwind plugin type mismatch.
- Inspected flat icon files and Android landing screenshots at 1280 and 402 px.
  Browser checks show no icon shadow/filter/border and no horizontal overflow.
  T3 screenshots timed out twice; a separate headless browser was used and
  closed after verification.
- ICO header/directory verified at **16/32/48/64 px**. Favicon and touch links
  use generated content hashes; native renders cannot overwrite web output.
- `mise run landing:deploy` produced READY deployment
  [`dpl_HKsQXb6fWpm9dyisXts2SpAVNvx7`](https://vercel.com/mihai-crisans-projects/busu-cluj/HKsQXb6fWpm9dyisXts2SpAVNvx7),
  `https://busu-cluj-1g95cm6s5-mihai-crisans-projects.vercel.app`, serving the
  existing www/apex production aliases.
- All nine live icon/favicon/social/design files returned **HTTP 200** and
  matched local bytes. Both apex and www `/favicon.ico` requests return the new
  ICO. All four localized main/Android pages contain the new hashed favicon
  links and the correct platform icon in all three placements. Live mobile
  checks confirm flat main and circular Android icons without CSS effects.
