#!/usr/bin/env bash
# Rebuilds src/assets/fonts/intern-latin.woff2, the file visitors download, from the full Intern next to it:
# Romanian and English characters, weights 400 and up, both ends of the optical size axis.
# Usage: mise run landing:font
set -euo pipefail
cd "$(dirname "$0")/../src/assets/fonts"

CHARACTERS=(
  U+0020-007E U+00A0-00FF             # Latin-1
  U+0102-0103 U+0218-021B             # ă ș ț
  U+015E-015F U+0162-0163             # ş ţ with a cedilla, as older data spells them
  U+2010-2015 U+2018-201E U+2022 U+2026 # dashes, quotes, bullet, ellipsis
  U+2032-2033 U+2039-203A U+2212      # primes, single guillemets, minus
  U+20AC U+2122                       # € ™
)
# kerning and accents, the colon that sits higher between digits (calt) and tabular-nums (tnum)
FEATURES=kern,mark,mkmk,ccmp,locl,calt,tnum

fonttools() { uvx --quiet --from fonttools==4.60.1 --with brotli==1.1.0 "$@"; }

weights=$(mktemp -t intern).ttf
trap 'rm -f "$weights" "${weights%.ttf}"' EXIT
fonttools fonttools varLib.instancer --quiet --no-recalc-timestamp intern-variable.woff2 wght=400:900 --output "$weights"
fonttools pyftsubset "$weights" \
  --unicodes="$(IFS=,; echo "${CHARACTERS[*]}")" \
  --layout-features="$FEATURES" \
  --flavor=woff2 \
  --output-file=intern-latin.woff2
ls -l intern-latin.woff2
