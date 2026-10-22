# Flat website icons

Mihai confirmed on 2026-10-22: keep native iPhone glass, flatten web and Android.
The website renders the selected outlined SVGs directly with solid fills. No
Composer-lit PNG, rim, CSS border, filter or icon shadow is used.

| File in `apps/landing/public/` | Use |
|---|---|
| `icon.png` | 512 px flat rounded square; main hero, navigation and footer |
| `icon-android.png` | 512 px flat circle; Android hero, navigation and footer |
| `favicon.svg` | Scalable flat favicon |
| `favicon.png` | 64 px PNG fallback |
| `favicon.ico` | 16/32/48/64 px ICO fallback, including conventional root requests |
| `apple-touch-icon.png` | Opaque 180 px square; iOS supplies its home-screen mask |
| `og-ro.jpg`, `og-en.jpg` | Existing social-card compositions with a flat icon |

Production palette: canvas `#6D44B8`, bu `#FFFFFF`, su `#D0C2F7`. The 1024-unit
lettering and placement are unchanged. Shapes are applied only to these
derived website assets; the canonical Composer SVG layers remain unmasked.

Regenerate with:

```sh
python3 assets/brand-kit/icon-exploration-2026-10/final/export-web.py
bun run --cwd apps/landing build
```

The exporter uses Python, rsvg-convert and ImageMagick. It also generates
`apps/landing/src/icon-versions.json`; the base layout adds these content
hashes to favicon and touch URLs to refresh cached artwork. Include that
manifest with regenerated assets. The full `export-native.py` workflow runs
the web exporter too, while keeping native iPhone materials separate.

The corrected deployment is
[`dpl_HKsQXb6fWpm9dyisXts2SpAVNvx7`](https://vercel.com/mihai-crisans-projects/busu-cluj/HKsQXb6fWpm9dyisXts2SpAVNvx7),
serving [busu-cluj.app](https://busu-cluj.app). All nine live
icon/favicon/social/design files were compared byte-for-byte to local outputs.
The ICO header/directory contains exactly the four intended sizes, and both
apex and www `/favicon.ico` requests return the new file with HTTP 200.
