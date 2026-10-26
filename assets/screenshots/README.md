# App screenshots

Raw simulator/emulator captures, one folder per platform, locale and date:
iPhone 17 Pro (1206 × 2622) driven headlessly with the `axe` CLI, and the Pixel
8 emulator (1080 × 2400) driven with `adb`. Both use a 9:41 status bar override
and the location set to Piața Unirii.

iOS landing screens are baked from the newer release-build library in
`assets/app-store/raw/` (see its `INDEX.md`); Android ones from these:

```bash
# hero (hand + phone): screen layer only, alpha copied from the previous bake
magick <shot>.png -resize 764x1640! mask.png -alpha off -compose CopyOpacity -composite screen-map-<locale>.png

# feature / showcase cards: screen baked under the bezel
magick -size 823x1663 xc:none \
  \( <shot>.png -resize 764x1640! mask.png -alpha off -compose CopyOpacity -composite \) \
  -compose Over -geometry +29+13 -composite \
  apps/landing/public/phone-frame.png -geometry +0+0 -composite \
  -resize 640x apps/landing/public/screens/<locale>/<name>.png
```

`mask.png` is `magick apps/landing/public/screen-map-ro.webp -alpha extract mask.png`.
Convert the results to webp (q84) and avif (q60).

Android screens go into the repo-owned thin frame
(`assets/landing-mocks/android-phone-modern/thin-frame/thin-frame.png`, screen
769 × 1709 at +28+26, corner radius 58):

```bash
magick -size 825x1760 xc:none \
  \( <shot>.png -resize 769x1709! \
     \( -size 769x1709 xc:black -fill white -draw "roundrectangle 0,0,768,1708,58,58" \) \
     -alpha off -compose CopyOpacity -composite \) \
  -compose Over -geometry +28+26 -composite \
  assets/landing-mocks/android-phone-modern/thin-frame/thin-frame.png -geometry +0+0 -composite \
  -resize 640x apps/landing/public/screens/android/<locale>/<name>.png
```

The same composite at full 825 px width is the `/android` hero phone
(`screen-android-<locale>.webp`).
