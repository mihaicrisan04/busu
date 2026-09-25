# App screenshots

Raw iPhone 17 Pro simulator captures (1206 × 2622), one folder per locale and
date. Taken with a 9:41 status bar override, location set to Piața Unirii, and
the `axe` CLI driving the simulator headlessly.

Landing assets are derived from these:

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
