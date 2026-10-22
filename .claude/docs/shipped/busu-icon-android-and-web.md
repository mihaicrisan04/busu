# Busu icon Android and web rollout

> **Status:** complete · **Updated:** 2026-10-22

## Goal and authorization

Extend the selected original bu / su icon to Android and the canonical design docs, then deploy the landing page to production. Mihai explicitly requested Android/docs updates and authorized redeploying the landing. The previous iOS and local web integration is recorded in `../../docs/shipped/busu-icon-integration.md`.

## Approach and scope

Reuse the exact outlined lettering from `assets/brand-kit/icon-exploration-2026-10/final/busu-block/` and the palettes in the native production/dev documents. Generate flat Android VectorDrawables for adaptive foreground, monochrome, notifications and welcome imagery. Keep Android's 108 dp adaptive layers and central 66 dp safe circle; let Android supply masks and themed tint. Production stays purple and dev stays teal. Replace the old welcome bus illustration with the selected app identity, with light/dark production colours.

Update `docs/design.md` and its public landing copy, the brand-kit index, integration verification and app-assets plan. Validate Android resources/build and landing checks, deploy the existing linked Vercel project using the repository task, then compare live icon/docs bytes to local assets. No Play Store publication, push or PR is included.

## Steps

1. Add reproducible Android vector export and integrate adaptive/themed/splash/welcome resources.
2. Update brand contract and handoff documentation; build Android and landing and run `mise run check`.
3. Deploy landing to `busu-cluj.app`, verify production assets and pages, record deployment and validation, and archive this plan.

## Risks and validation

- Adaptive icons and splash use different clipping areas: keep lettering within the documented safe zone and visually inspect an Android emulator.
- Build resources for both debug and release so teal overrides cannot affect production. Do not read local secret/property files; let normal build tooling consume its existing configuration.
- The unchanged Astro/Tailwind Vite type mismatch was already reproduced; report its current state separately from successful asset/build/deployment checks.
- Verify Vercel project metadata and production domain before deploying, then check the resulting production alias and downloaded asset hashes. Preserve the existing social-card compositions and original exploration sources.

## Completion

Android adaptive/themed/notification vectors and light/dark welcome identity
are generated from the selected native SVG layers and palette. The final debug
build and production resource compilation passed. Inspected the new teal icon
and Romanian **Busu Dev** label on Android 16. The absent Mapbox token causes
the existing map initialization to throw, limiting full welcome-flow runtime
verification; no release APK was published. The existing Astro/Tailwind type
mismatch still fails `mise run check`; lint and the landing production build
pass.

Ran `mise run landing:deploy` with explicit bun install/build commands.
Deployment `dpl_8hy9QtUCUdAKYi1DtXkwkuKiTfxM` is READY on `busu-cluj.app` and
`www.busu-cluj.app`. Live icon, favicon, touch, both social cards and design
document all returned HTTP 200 and matched local bytes. Browser checks passed
for the RO/EN main and Android landing pages at mobile width, with a desktop
check on the main page. Documentation and regeneration guides reflect the
current cross-platform identity and deployment. Details and limits are in
`assets/brand-kit/icon-exploration-2026-10/final/NATIVE-INTEGRATION.md`.

No git push or PR was performed; the implementation belongs to the icon exploration branch.
