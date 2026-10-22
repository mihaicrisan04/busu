# Flat website identity and Android shape correction

> **Status:** complete · **Updated:** 2026-10-22

## Goal and authorization

Mihai reported the missing ICO favicon, asked for Android-style rounded icons,
and rejected the quality of the glass/glow border treatment. Correct the web
and Android presentation and redeploy the already authorized landing. Keep the
selected original bu / su geometry and palettes. Mihai explicitly confirmed:
keep native iPhone glass; flatten web and Android.

## Context and approach

`final/export-native.py` reused Composer-lit PNGs for website icon, favicon and
social cards. `.app-icon` added a CSS shadow/rim. No `public/favicon.ico`
exists. `AndroidPage.astro` reused the same Apple-shaped image as the main site;
Android's actual launcher is already a flat adaptive icon, but its welcome
mark has a rounded-square clip.

Add a separate reproducible flat web exporter using the same outlined SVGs and
palette: rounded-square main icon, circular Android icon, SVG/PNG/multisize ICO
favicons, opaque touch icon, and flat social-card icon replacements. Use
content hashes in favicon URLs so changed artwork invalidates cached links.
Remove the CSS rim/shadow. Use the circular asset across Android landing
hero/navigation/footer and `CircleShape` for the Android welcome mark. Native
source SVGs remain unmasked; shape treatments belong only to derived web
assets and platform UI.

## Steps and validation

1. Implement the exporter and platform-specific icon usage; preserve the exact
   source paths and original rounds. Update the brand contract and guides.
2. Run landing build, `mise run check`, Android debug build and inspect the
   pages at desktop/mobile widths. Decode the ICO directory and check all
   intended sizes; verify circle/flat fills and no shadow/filter in browser.
3. Redeploy via `mise run landing:deploy`; compare all live icon/favicon/social
   bytes to local files and verify the new favicon links. Record results and
   archive this plan. The known Astro/Tailwind type mismatch and absent Android
   Mapbox token remain independent validation limits.

## Completion

Added a flat SVG-based web exporter, circular Android landing assets and
welcome clip, SVG/PNG/ICO favicons and content-hashed favicon/touch links.
Removed the icon CSS rim/shadow. Kept native iPhone glass as explicitly
confirmed. Landing and Android debug builds passed. `mise run check` reports
only the existing Astro/Vite/Tailwind type mismatch; lint passes 56 files.

Inspected the flat assets and Android page at desktop/mobile sizes; verified
no icon border/shadow/filter in browser. The ICO contains 16/32/48/64 px frames.
Deployed `dpl_HKsQXb6fWpm9dyisXts2SpAVNvx7` to the existing www/apex aliases;
all nine live assets match local bytes, all four locale/platform pages have
correct icon and hashed favicon references, and root `/favicon.ico` returns
the new file on both domains. Native iPhone documents remain unchanged. Full
Android welcome runtime inspection remains limited by the existing missing
Mapbox token. Regeneration, validation and deployment details are in
`assets/brand-kit/icon-exploration-2026-10/final/WEB-ICONS.md` and
`NATIVE-INTEGRATION.md`. No git push or PR was performed.
