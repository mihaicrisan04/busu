# Reusable ultra-thin Android frame

This unbranded frame is the reusable option in the modern mockup set. It was
generated with the built-in image tool, keyed to transparency locally, widened
to match the current 1080 × 2400 screenshots, and given a deterministic round
camera cutout.

Run the compositor with newer screenshots:

```bash
bun assets/landing-mocks/android-phone-modern/thin-frame/compose.mjs /path/to/screenshots
```

The final frame is 825 × 1760. Its screenshot box is left 28 px, top 26 px,
width 769 px, height 1709 px, with a 58 px corner radius.

## Final generation prompt

> Edit the previous generated ultra-thin Android phone frame. Change only the
> proportions: make the entire phone and usable green display opening 15%
> wider so the opening is exactly 9:20 portrait for a 1080 × 2400 screenshot.
> Preserve extremely thin uniform bezels, graphite flat aluminum rails, softly
> rounded modern Galaxy S26-style corners, right-side buttons, straight-on
> view, lighting, and crisp edge detail. Keep the centered black punch-hole
> camera perfectly circular and small. Keep the outer background and display
> opening uniform solid #00ff00. No content, logo, text, watermark, perspective,
> tilt, notch, Dynamic Island, bottom chin, or home indicator.

`sources/thin-frame-chroma.png` is the built-in generation output and
`sources/thin-frame-extracted.png` is the locally keyed intermediate. The first
narrower draft is retained alongside them for comparison.
