#!/usr/bin/env python3
"""Rebuild the round from flat geometry and cached SF Pro Rounded outlines."""
import base64
import concurrent.futures
import html
import json
import math
from pathlib import Path
import re
import subprocess

ROUND = Path(__file__).resolve().parents[1]
ROOT = ROUND.parent
TYPE = json.loads((ROUND / 'tools/type-outlines.json').read_text())
THEMES = {
    'default': {'background': '#6D44B8', 'primary': '#FFFFFF', 'secondary': '#D0C2F7', 'ink': '#4B2E83'},
    'dark': {'background': '#131316', 'primary': '#BCA6F0', 'secondary': '#D0C2F7', 'ink': '#131316'},
    'tinted': {'background': '#242424', 'primary': '#FFFFFF', 'secondary': '#B8B8B8', 'ink': '#242424'},
}
SIZES = (1024, 180, 120, 60, 32)


def transform(d, sx=1, sy=None, tx=0, ty=0, angle=0, cx=512, cy=512):
    sy = sx if sy is None else sy
    a = math.radians(angle)
    tokens = re.findall(r'[MLCQZ]|-?(?:\d*\.\d+|\d+)', d)
    output = []
    i = 0
    while i < len(tokens):
        token = tokens[i]
        if token in ('M', 'L', 'C', 'Q', 'Z'):
            output.append(token)
            i += 1
        else:
            x, y = float(token) * sx + tx, float(tokens[i + 1]) * sy + ty
            x, y = cx + (x - cx) * math.cos(a) - (y - cy) * math.sin(a), cy + (x - cx) * math.sin(a) + (y - cy) * math.cos(a)
            output.append(f'{x:.3f} {y:.3f}')
            i += 2
    return ' '.join(output)


def rect(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    return (
        f'M{x+r} {y} L{x+w-r} {y} Q{x+w} {y} {x+w} {y+r} '
        f'L{x+w} {y+h-r} Q{x+w} {y+h} {x+w-r} {y+h} '
        f'L{x+r} {y+h} Q{x} {y+h} {x} {y+h-r} '
        f'L{x} {y+r} Q{x} {y} {x+r} {y} Z')


def circle(x, y, r):
    k = .5522847498 * r
    return (f'M{x+r} {y} C{x+r} {y+k} {x+k} {y+r} {x} {y+r} '
            f'C{x-k} {y+r} {x-r} {y+k} {x-r} {y} '
            f'C{x-r} {y-k} {x-k} {y-r} {x} {y-r} '
            f'C{x+k} {y-r} {x+r} {y-k} {x+r} {y} Z')


def capsule(x1, y1, x2, y2, width):
    length = math.hypot(x2-x1, y2-y1)
    return transform(rect(x1-width/2, y1-width/2, length+width, width, width/2),
                     angle=math.degrees(math.atan2(y2-y1, x2-x1)), cx=x1, cy=y1)


def letter(text, x, y, width=None, height=None, angle=0):
    glyph = TYPE[text]
    scale = width / glyph['width'] if width else height / glyph['height']
    return transform(glyph['d'], sx=scale, tx=x, ty=y, angle=angle)


def layer(name, role, *paths):
    return {'name': name, 'role': role, 'paths': list(paths)}


def svg(layers, theme='default', background=False):
    colors = THEMES[theme]
    body = f'<path fill="{colors["background"]}" d="M0 0 L1024 0 L1024 1024 L0 1024 Z"/>' if background else ''
    for item in layers:
        for path in item['paths']:
            body += f'<path fill="{colors[item["role"]]}" fill-rule="evenodd" d="{path}"/>'
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">{body}</svg>\n'


concepts = []


def concept(slug, name, pitch, difference, risk, effort, layers):
    concepts.append(dict(slug=slug, name=name, pitch=pitch, difference=difference, risk=risk, effort=effort, layers=layers))

# A monogram with typographic counters, rather than another double-loop route.
b = TYPE['B']
bscale = 600 / b['height']
concept('01-big-b', 'Big B', 'A big, soft initial. Almost all weight; no fussy route detail.',
        'SF Pro Rounded Black, with deep open counters and a slight forward lean. Unlike the archive, this embraces lettering rather than disguising it as a route.',
        'Strong ownership of the name, weaker public-transport cue.', 'low',
        [layer('rounded-b', 'primary', letter('B', 512-b['width']*bscale/2, 208, height=600, angle=-5))])

# True apertures: the windows and lamps are not purple stickers.
body = 'M382 270 C302 270 252 318 252 404 L252 650 Q252 716 310 726 L310 764 Q310 790 338 790 L364 790 Q392 790 392 762 L392 734 L632 734 L632 762 Q632 790 660 790 L686 790 Q714 790 714 764 L714 726 Q772 716 772 650 L772 404 C772 318 722 270 642 270 Z'
window = 'M370 354 L654 354 Q690 354 690 390 L690 498 Q690 534 654 534 L370 534 Q334 534 334 498 L334 390 Q334 354 370 354 Z'
concept('02-little-local', 'Little local', 'A squat city bus with a big windscreen and just two lamps.',
        'A broad, almost toy-block silhouette; no mirrors, destination text, road ribbon, yellow lamps, or illustrated mouth from the old bus study.',
        'Immediately readable, but the most familiar category symbol.', 'low',
        [layer('bus-body', 'primary', body+' '+window+' '+circle(358, 628, 35)+' '+circle(666, 628, 35)),
         layer('bumper', 'secondary', rect(444, 612, 136, 32, 16))])

# A single fat elbow, with one generous stop counter.
route = 'M302 224 C348 224 382 258 382 304 L382 506 C382 582 432 628 506 628 L620 628 L620 780 L506 780 C338 780 230 672 230 506 L230 304 C230 258 264 224 302 224 Z'
concept('03-one-bend', 'One bend', 'One fat route. One oversized stop. A simpler kind of transit mark.',
        'A single open bend replaces the archive’s two thin closed loops; the dot is the destination, not a monogram junction.',
        'Can read as an L or a pipe; the stop counter carries the meaning.', 'low',
        [layer('route', 'primary', route),
         layer('stop', 'primary', circle(688,704,110)+' '+circle(688,704,48))])

marker = 'M374 282 L650 282 C746 282 796 342 796 432 L796 530 C796 608 750 654 686 670 L564 782 Q538 806 520 778 L460 682 L374 682 C278 682 228 624 228 532 L228 432 C228 340 278 282 374 282 Z'
marker_window = rect(310, 366, 404, 166, 52)
concept('04-here-bus', 'Here, bus', 'A bus-shaped map marker, with a soft offset pointer.',
        'A wide vehicle marker rather than the archive’s symmetrical teardrop pin. No map texture or separate floating dot.',
        'May read as a speech bubble; the windscreen and lamps need to lead.', 'medium',
        [layer('vehicle-marker', 'primary', marker+' '+marker_window+' '+circle(346,601,30)+' '+circle(678,601,30))])

# Same typeface, two lines, sized to preserve the actual proportions.
scale = 340/TYPE['bu']['height']
line1 = transform(TYPE['bu']['d'], sx=scale, tx=512-TYPE['bu']['width']*scale/2, ty=198)
line2 = transform(TYPE['su']['d'], sx=scale, tx=512-TYPE['su']['width']*scale/2, ty=562)
concept('05-busu-block', 'bu / su', 'The whole name, packed into a chunky two-line word block.',
        'An editorial name crop rather than a route symbol. SF Pro Rounded Black, outlined; the word stays inside the safe inset instead of bleeding under the mask.',
        'Most distinctive at large sizes; the four letters become texture at 32 px.', 'medium',
        [layer('bu', 'primary', line1), layer('su', 'secondary', line2)])

poles = capsule(450,440,330,252,60)+' '+capsule(598,440,478,252,60)
roof = 'M362 426 L662 426 C750 426 798 478 798 560 L798 688 Q798 738 748 738 L276 738 Q226 738 226 688 L226 560 C226 478 274 426 362 426 Z'
concept('06-trolley-crown', 'Trolley crown', 'Two thick collector poles give a tiny trolleybus a big signature.',
        'A trolley-specific silhouette, with a low panoramic cabin and no wheels or lamps. The poles do the identity work.',
        'Most Cluj-specific gesture, but can suggest a tram or an antenna.', 'medium',
        [layer('collector-poles', 'secondary', poles),
         layer('trolley-cabin', 'primary', roof+' '+rect(312,514,400,136,44))])

# Soft scallops, not a sticker border, drop shadow, or pre-rounded icon tile.
points=[]
for i in range(16):
    a = -math.pi/2 + i*math.pi/8
    r = 326 if i%2==0 else 294
    points.append((512+math.cos(a)*r,512+math.sin(a)*r))
badge=''
for i,p in enumerate(points):
    nxt=points[(i+1)%16]
    mid=((p[0]+nxt[0])/2,(p[1]+nxt[1])/2)
    if i==0:
        prev=points[-1]
        badge=f'M{(prev[0]+p[0])/2:.3f} {(prev[1]+p[1])/2:.3f} '
    badge+=f'Q{p[0]:.3f} {p[1]:.3f} {mid[0]:.3f} {mid[1]:.3f} '
badge+='Z'
glyph=TYPE['b']; scale=416/glyph['height']
concept('07-busu-seal', 'Busu seal', 'A soft, scalloped stamp with a bouncing lowercase b.',
        'A flat badge silhouette with no peeling corner, outline, shadow, or glass. The large lowercase letter is the only internal detail.',
        'Playful and memorable, but can feel like a lifestyle or sticker brand.', 'medium',
        [layer('seal', 'primary', badge),
         layer('lowercase-b', 'ink', letter('b',512-glyph['width']*scale/2,304,height=416,angle=-8))])

sidebody = 'M294 344 L678 344 C750 344 794 390 794 458 L794 596 Q794 638 752 638 L272 638 Q230 638 230 596 L230 408 Q230 344 294 344 Z'
sidewindows = rect(300,414,160,126,30)+' '+rect(502,414,212,126,30)
concept('08-sidekick', 'Sidekick', 'A low, wide bus that looks ready to leave the stop.',
        'Side profile, two oversized windows and two wheels, gently pitched forward. A different silhouette from every front-facing archive bus.',
        'Reads as a bus quickly, but less compact than a monogram at 32 px.', 'low',
        [layer('wheels', 'secondary', transform(circle(362,658,64),angle=-8),transform(circle(666,658,64),angle=-8)),
         layer('bus-profile', 'primary', transform(sidebody+' '+sidewindows,angle=-8))])

left = transform(rect(224,352,170,380,80)+' '+rect(261,402,96,78,28),angle=-16,cx=309,cy=542)
right = transform(rect(630,352,170,380,80)+' '+rect(667,402,96,78,28),angle=16,cx=715,cy=542)
center = rect(408,206,208,570,96)+' '+rect(449,266,126,110,38)+' '+rect(449,612,126,84,30)
concept('09-three-together', 'Three together', 'A tiny top-down fleet: three modes sharing one map.',
        'Three solid capsule vehicles replace the archive’s abstract three-arm network. The center vehicle is longer, like a tram, while flanking vehicles fan out.',
        'More layers and weaker separation between the vehicles at tiny sizes.', 'medium',
        [layer('left-vehicle', 'secondary', left),layer('right-vehicle', 'secondary', right),layer('center-vehicle', 'primary', center)])

# A broad bearing marker with a round stop aperture, tilted toward the next stop.
arrow = 'M326 378 L564 378 L564 304 Q564 268 594 284 L810 460 Q842 486 810 512 L594 688 Q564 710 564 670 L564 594 L326 594 C254 594 218 552 218 486 C218 420 254 378 326 378 Z'
arrow = transform(arrow+' '+circle(350,486,54),angle=-23)
concept('10-go-stop', 'Go stop', 'A round-ended movement marker with a stop punched through it.',
        'One bold bearing arrow, no speed lines, live pulse, or double-loop monogram. The circular aperture keeps a route-stop clue inside the silhouette.',
        'Can read as navigation, media, or a fish; transit ownership needs testing.', 'medium',
        [layer('bearing-marker', 'primary', arrow)])


def render(job):
    source, target, size = job
    subprocess.run(['rsvg-convert','--width',str(size),'--height',str(size),'-o',str(target),str(source)],check=True)


jobs=[]
manifest=[]
for c in concepts:
    folder=ROUND/c['slug']; folder.mkdir(exist_ok=True)
    for i,item in enumerate(c['layers'],1):
        (folder/f'foreground-{i}.svg').write_text(svg([item]))
    mapping=[]
    for i,item in enumerate(c['layers'],1):
        mapping.append(f'| {i} | `foreground-{i}.svg` | {item["name"]} | '+ ' | '.join(f'`{THEMES[t][item["role"]]}`' for t in THEMES)+' |')
    for theme in THEMES:
        source=folder/f'preview-{theme}.svg'
        source.write_text(svg(c['layers'],theme,background=True))
        for size in SIZES:
            jobs.append((source,folder/f'preview-{theme}-{size}.png',size))
    notes=f'''# {c['slug'][:2]} — {c['name']}

{c['pitch']}

{c['difference']}

## Composer layers

Solid canvas fill: default `#6D44B8`; dark `#131316`; mono/tinted `#242424`. Set the background in Icon Composer; no background SVG is needed. Import only the numbered foreground SVGs in ascending order, all at their original 1024 × 1024 position and scale. Each SVG is one proposed group; {len(c['layers'])} foreground group(s).

| Group (back → front) | File | Content | Default | Dark | Mono/tinted |
|---|---|---|---|---|---|
{chr(10).join(mapping)}

All foreground files contain outlined, flat, solid vector paths on transparency. Apertures are real cutouts. No source mask, stroke, baked lighting, gradients, shadow, raster art, or live fonts. Meaning does not depend on color. Ink layers stay dark while the main silhouette turns lavender in dark mode; the table gives the exact fills.

## Review

- Refinement effort: **{c['effort']}**. Design risk: {c['risk']}
- `preview-default-1024.png`, `preview-dark-1024.png`, and `preview-tinted-1024.png` are flat square composites, not native Liquid Glass renders.
- Every appearance also has **180 / 120 / 60 / 32 px** exports. `size-strip.png` combines all three at actual pixel sizes; CSS masking on the HTML page is only a review approximation of the system shape.
- Mono/tinted is a deliberately grayscale source study; the system chooses the final tint. Clear appearances and final glass settings need native Composer review after shortlisting.
- Start with an opaque silhouette; try Composer glass on the broad primary group, keep small detail/specular restrained, and use neutral shadow only if needed. The final material treatment is intentionally open for feedback.
'''
    (folder/'NOTES.md').write_text(notes)
    manifest.append({k:v for k,v in c.items() if k!='layers'} | {'groups':len(c['layers']), 'backgrounds':{t:THEMES[t]['background'] for t in THEMES}, 'layers':[{'file':f'foreground-{i}.svg','name':v['name'],'fills':{t:THEMES[t][v['role']] for t in THEMES}} for i,v in enumerate(c['layers'],1)]})

with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
    list(pool.map(render,jobs))

# Actual-pixel strips, rendered from the same vectors, not browser screenshots.
for c in concepts:
    folder=ROUND/c['slug']
    rows=[]
    for theme in THEMES:
        parts=[]
        for size in SIZES[1:]:
            parts+=['(',str(folder/f'preview-{theme}-{size}.png'),'-background','#F3F1F7','-gravity','south','-extent',f'{size+16}x208','-splice','0x24','-font','/System/Library/Fonts/SFNSRounded.ttf','-pointsize','12','-fill','#50445F','-annotate','+0+6',str(size),')']
        row=folder/f'.strip-{theme}.png'
        subprocess.run(['magick',*parts,'+append','-background','#F3F1F7','-gravity','north','-splice','0x28','-font','/System/Library/Fonts/SFNSRounded.ttf','-pointsize','13','-fill','#50445F','-annotate','+0+6',theme.title(),str(row)],check=True)
        rows.append(str(row))
    subprocess.run(['magick',*rows,'-append',str(folder/'size-strip.png')],check=True)
    for row in rows: Path(row).unlink()

tiles=[]
for c in concepts:
    tile=ROUND/('.tile-'+c['slug']+'.png')
    subprocess.run(['magick',str(ROUND/c['slug']/'preview-default-180.png'),'-background','#F3F1F7','-gravity','north','-extent','212x220','-font','/System/Library/Fonts/SFNSRounded.ttf','-pointsize','14','-fill','#50445F','-gravity','south','-annotate','+0+10',c['slug'][:2]+' '+c['name'],str(tile)],check=True)
    tiles.append(str(tile))
subprocess.run(['magick','montage',*tiles,'-tile','5x2','-geometry','+12+12','-background','#F3F1F7',str(ROUND/'contact-sheet.png')],check=True)
for tile in tiles: Path(tile).unlink()

(ROUND/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')


def image_data(path):
    return 'data:image/png;base64,'+base64.b64encode(path.read_bytes()).decode()


cards=[]
for c in concepts:
    folder=ROUND/c['slug']
    themes=''.join(f'<figure><img class="icon theme-icon" width="1024" height="1024" alt="{html.escape(c["name"])} {theme} flat preview" src="{image_data(folder/f"preview-{theme}-1024.png")}"><figcaption>{"Mono / tinted" if theme=="tinted" else theme.title()}</figcaption></figure>' for theme in THEMES)
    sizes=''.join(f'<figure><img class="icon size-icon" style="width:{size}px;height:{size}px" width="{size}" height="{size}" alt="{html.escape(c["name"])} at {size} pixels" src="{image_data(folder/f"preview-default-{size}.png")}"><figcaption>{size}</figcaption></figure>' for size in SIZES[1:])
    cards.append(f'''<article id="{c['slug']}" data-id="{c['slug'][:2]}">
<div class="card-heading"><div><span class="number">{c['slug'][:2]}</span><h2>{html.escape(c['name'])}</h2></div><button class="pick" aria-pressed="false" aria-label="Shortlist {html.escape(c['name'])}">＋ Shortlist</button></div>
<p class="pitch">{html.escape(c['pitch'])}</p>
<div class="themes">{themes}</div>
<details open><summary>Actual-size check · 180 / 120 / 60 / 32</summary><div class="sizes">{sizes}</div><p class="micro">Actual pixels, including the 60 px and 32 px checks below. All three appearances have these PNG exports.</p></details>
<div class="meta"><span>{len(c['layers'])} foreground group{'s' if len(c['layers'])>1 else ''}</span><span>{c['effort']} refinement effort</span></div>
<p class="risk"><strong>Watch:</strong> {html.escape(c['risk'])}</p>
</article>''')

page='''<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Busu · icon round 01</title><style>
:root {color-scheme:light dark;--paper:var(--card,#fff);--ink:var(--foreground,#1c1529);--quiet:var(--muted-foreground,#6e6579);--line:var(--border,#e3ddec);--purple:#6D44B8}
*{box-sizing:border-box}body{margin:0;color:var(--ink);font:15px/1.5 ui-rounded,"SF Pro Rounded",system-ui,sans-serif}h1,h2,p,figure{margin:0}header{padding:8px 0 24px} .eyebrow{color:var(--quiet);font-size:11px;letter-spacing:.13em;text-transform:uppercase;font-weight:750}h1{font-size:clamp(30px,5.8vw,47px);letter-spacing:-.05em;line-height:1.07;margin:10px 0 14px;max-width:650px}header>p{max-width:650px;color:var(--quiet);font-size:15px}.toolbar{display:flex;flex-wrap:wrap;gap:8px;align-items:center;margin-top:20px}button{font:inherit;cursor:pointer;border:1px solid var(--line);color:var(--ink);background:var(--paper);border-radius:99px;padding:7px 12px;font-size:12px;font-weight:700}button:focus-visible,summary:focus-visible{outline:3px solid #BCA6F0;outline-offset:3px}button[aria-pressed=true]{background:#6D44B8;border-color:#6D44B8;color:#fff}.selection{color:var(--quiet);font-size:12px;margin-top:10px;min-height:20px}.grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}article{padding:18px;background:var(--paper);border:1px solid var(--line);border-radius:20px;min-width:0}.card-heading{display:flex;align-items:center;justify-content:space-between;gap:8px}.card-heading>div{display:flex;align-items:baseline;gap:9px}.number{color:var(--quiet);font-size:12px;font-weight:750}h2{font-size:21px;letter-spacing:-.035em}.pick{padding:5px 9px;font-size:11px;white-space:nowrap}.pitch{font-size:13px;color:var(--quiet);margin-top:9px;min-height:59px}.themes{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,.46fr);gap:12px;margin-top:20px}.themes figure:first-child{grid-row:span 2}.icon{display:block;border-radius:23%;image-rendering:auto}.square .icon{border-radius:0}.theme-icon{width:100%;height:auto}.themes figcaption,.sizes figcaption{font-size:10px;color:var(--quiet);margin-top:7px;text-align:center}.themes figure:first-child figcaption{font-weight:750}details{margin-top:18px;border-top:1px solid var(--line);padding-top:12px}summary{cursor:pointer;font-size:11px;font-weight:700;color:var(--quiet)}.sizes{display:flex;flex-wrap:wrap;align-items:flex-end;gap:12px;margin-top:16px;padding-bottom:8px}.sizes figure{flex-shrink:0}.micro{font-size:10px;color:var(--quiet);margin:8px 0 3px}.meta{display:flex;justify-content:space-between;gap:8px;font-size:10px;color:var(--quiet);margin-top:16px}.risk{font-size:11px;margin-top:9px;color:var(--quiet)}.risk strong{color:var(--ink)}footer{padding:24px 0 12px;color:var(--quiet);font-size:12px}footer p+p{margin-top:10px}a{color:inherit;text-underline-offset:3px}.only-picks article:not(.selected){display:none}.default-only .themes{grid-template-columns:1fr}.default-only .themes figure:not(:first-child){display:none}.default-only .themes figure:first-child{grid-row:auto}.default-only .theme-icon{width:180px;max-width:100%;margin:auto}@media(max-width:580px){.grid{grid-template-columns:1fr}article{padding:18px}.pitch{min-height:0}.themes{gap:14px}.theme-icon{max-width:220px;margin:auto}}@media(prefers-color-scheme:dark){:root{--paper:var(--card,#221d2b);--ink:var(--foreground,#f4effb);--quiet:var(--muted-foreground,#bdb4cb);--line:var(--border,#3e354c)}}
</style></head><body>
<header><div class="eyebrow">Busu Cluj · October 2026 · Round 01</div><h1>A little more Busu.</h1><p>Ten ways to make the icon rounder, bolder, and more playful. Same purple, different personalities. Pick two or three directions to push next.</p><div class="toolbar"><button id="mask" aria-pressed="true">Rounded review crop</button><button id="appearance" aria-pressed="false">Focus default</button><button id="filter" aria-pressed="false">Shortlist only</button><button id="sizes" aria-pressed="true">Size checks open</button></div><div class="selection" aria-live="polite">Nothing shortlisted yet. Selections stay in this page session.</div></header>
<main class="grid">CARDS</main>
<footer><p><strong>Composer sources:</strong> every concept has 1–3 separate 1024 × 1024 foreground SVGs, a solid background recipe, appearance mappings, and 1024 / 180 / 120 / 60 / 32 px PNGs. Lettering is outlined SF Pro Rounded Black.</p><p>These are flat shape studies. Rounded crops here approximate the system mask; SVGs and PNG exports stay square. No fake glass, bevels, baked shadows, or gradients. Native clear appearances and Liquid Glass still need review in Composer after shortlisting. <a href="https://developer.apple.com/videos/play/wwdc2025/361/" target="_blank" rel="noreferrer">Apple’s layer workflow ↗</a></p><p>Nothing is installed in the app. No winner selected.</p></footer>
<script>
const cards=[...document.querySelectorAll('article')];
function toggle(button, action){button.addEventListener('click',()=>{const on=button.getAttribute('aria-pressed')!=='true';button.setAttribute('aria-pressed',String(on));action(on)})}
for(const card of cards){toggle(card.querySelector('.pick'),on=>{card.classList.toggle('selected',on);card.querySelector('.pick').textContent=on?'✓ Shortlisted':'＋ Shortlist';const chosen=cards.filter(c=>c.classList.contains('selected')).map(c=>c.dataset.id+' '+c.querySelector('h2').textContent);document.querySelector('.selection').textContent=chosen.length?'Shortlist: '+chosen.join(' · '):'Nothing shortlisted yet. Selections stay in this page session.'})}
toggle(document.querySelector('#mask'),on=>document.body.classList.toggle('square',!on));toggle(document.querySelector('#appearance'),on=>document.body.classList.toggle('default-only',on));toggle(document.querySelector('#filter'),on=>document.body.classList.toggle('only-picks',on));toggle(document.querySelector('#sizes'),on=>document.querySelectorAll('details').forEach(d=>d.open=on));
window.addEventListener('load',()=>{const images=[...document.images];console.log(JSON.stringify({cards:cards.length,images:images.length,broken:images.filter(i=>!i.complete||!i.naturalWidth).length,overflow:document.documentElement.scrollWidth>innerWidth,labels:document.querySelectorAll('button[aria-pressed]').length}))});
</script></body></html>'''.replace('CARDS','\n'.join(cards))
(ROUND/'review.html').write_text(page)
transport = page
for c in concepts:
    folder = ROUND/c['slug']
    for theme in THEMES:
        for size in SIZES:
            path = folder/f'preview-{theme}-{size}.png'
            transport = transport.replace(image_data(path), str(path))
Path('/tmp/busu-round-1-review-t3.html').write_text(transport)
print(f'Generated {len(concepts)} concepts, {sum(len(c["layers"]) for c in concepts)} foreground SVGs, {len(jobs)} theme/size PNGs, 10 strips, and review.html')
