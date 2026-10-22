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


def svg(layers, theme='default', background=False, palette=None):
    colors = (palette or THEMES)[theme]
    body = f'<path fill="{colors["background"]}" d="M0 0 L1024 0 L1024 1024 L0 1024 Z"/>' if background else ''
    for item in layers:
        for path in item['paths']:
            body += f'<path fill="{colors[item["role"]]}" fill-rule="evenodd" d="{path}"/>'
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">{body}</svg>\n'


concepts=[]


def concept(slug, name, family, parent, pitch, difference, risk, layers, palette=None):
    concepts.append(dict(slug=slug,name=name,family=family,parent=parent,pitch=pitch,difference=difference,risk=risk,effort='low',layers=layers,palette=palette or THEMES))


def row(text,weight,height,y,offset=0):
    g=TYPE[weight+'-'+text]
    scale=height/g['height']
    return transform(g['d'],sx=scale,tx=512-g['width']*scale/2+offset,ty=y)


word=[layer('bu','primary',row('bu','black',330,208)),layer('su','primary',row('su','black',330*TYPE['black-su']['height']/TYPE['black-bu']['height'],572))]
concept('A1-bold-stack','Bold stack','bu / su','05-busu-block',
    'Black weight, one colour, a little more space between the rows.',
    'Keeps the round-1 word block but opens the row gap to 34 px and makes both rows white. Two row groups preserve a simple Composer stack.',
    'The full name still takes more reading at 32 px than the B or bus.',word)


def loose_row(chars,height,bottom,offset):
    scale=height/TYPE['heavy-b']['height']
    width=sum(TYPE['heavy-'+ch]['width']*scale for ch in chars)+22
    x=512-width/2+offset
    result=[]
    for ch in chars:
        g=TYPE['heavy-'+ch]
        result.append(layer(ch,'primary',transform(g['d'],sx=scale,tx=x,ty=bottom-g['height']*scale)))
        x+=g['width']*scale+22
    return result

soft=loose_row('bu',330,538,-12)+loose_row('su',330,814,12)
for i,l in enumerate(soft):l['name']=f'letter-{i+1}-{l["name"]}'
concept('A2-soft-stack','Soft stack','bu / su','05-busu-block',
    'Heavy weight, more open counters, and a gently offset second row.',
    'Uses actual SF Pro Rounded Heavy rather than thinning the Black outlines. Four separately saved letters allow independent material control; the rows shift by only 12 px each.',
    'Softer at large sizes; thinner strokes need the 32 px check.',soft)

lavender={
    'default':{'background':'#D0C2F7','primary':'#4B2E83','secondary':'#6D44B8','ink':'#4B2E83'},
    'dark':{'background':'#4B2E83','primary':'#D0C2F7','secondary':'#BCA6F0','ink':'#131316'},
    'tinted':{'background':'#E0E0E0','primary':'#303030','secondary':'#606060','ink':'#303030'},
}
concept('A3-lavender-stack','Lavender stack','bu / su','05-busu-block',
    'The A1 shape, flipped to deep purple lettering on soft lavender.',
    'Exact A1 geometry and layer split: this is a controlled colour comparison. Dark mode uses a tram-purple field with pale lettering. Mono keeps the reverse-field polarity.',
    'A lighter home-screen presence; the default departs from the accent-purple field.',word,palette=lavender)

b=TYPE['black-B'];scale=620/b['height']
concept('B1-upright-black','Upright black','Big B','01-big-b',
    'A taller, upright Black initial. The most direct version.',
    'Removes round 1’s lean and increases the letter height from 600 to 620 px. The authentic font counters remain true cutouts; one group.',
    'Strong silhouette, limited transport meaning.',
    [layer('rounded-b','primary',transform(b['d'],sx=scale,tx=512-b['width']*scale/2,ty=202))])
b=TYPE['heavy-B'];scale=590/b['height']
concept('B2-soft-lean','Soft lean','Big B','01-big-b',
    'A softer Heavy B with a seven-degree bounce.',
    'Actual SF Pro Rounded Heavy opens the counters. A slightly smaller footprint balances the stronger lean; all geometry is baked into one path group.',
    'More personality, less solid weight at small sizes.',
    [layer('rounded-b','primary',transform(b['d'],sx=scale,tx=512-b['width']*scale/2,ty=217,angle=-7))])
upper='M324 210 L548 210 C678 210 752 266 752 362 C752 454 684 510 558 510 L260 510 L260 274 Q260 210 324 210 Z'
lower='M260 510 L564 510 C704 510 780 568 780 664 C780 760 704 814 564 814 L324 814 Q260 814 260 750 L260 510 Z'
concept('B3-two-tone-b','Two-tone B','Big B','01-big-b',
    'A bespoke, wider B with two pill-shaped counters and a lavender lower half.',
    'A hand-drawn monogram in the rounded font’s spirit, not another font weight. Two touching groups split at the waist; the upper/lower lobes have generous rounded-rectangle cutouts.',
    'The horizontal material seam needs native Composer inspection.',
    [layer('upper-b','primary',upper+' '+rect(424,310,164,106,46)),layer('lower-b','secondary',lower+' '+rect(424,606,186,112,48))])

basebody='M382 270 C302 270 252 318 252 404 L252 650 Q252 716 310 726 L310 764 Q310 790 338 790 L364 790 Q392 790 392 762 L392 734 L632 734 L632 762 Q632 790 660 790 L686 790 Q714 790 714 764 L714 726 Q772 716 772 650 L772 404 C772 318 722 270 642 270 Z'

def bus_transform(d,w,h,y):
    return transform(d,sx=w/520,sy=h/520,tx=512-w/2-252*w/520,ty=y-270*h/520)

w,h,y=588,516,254;x=512-w/2
wide=bus_transform(basebody,w,h,y)+' '+rect(x+78,y+82,w-156,196,48)+' '+circle(x+116,y+360,38)+' '+circle(x+w-116,y+360,38)
concept('C1-wide-local','Wide local','Little local','02-little-local',
    'A wider stance, larger window, and two broad lamps. No bumper.',
    'Expands the round-1 body from 520 to 588 px, keeping nearly the same height. Removes the small bumper for a single clean group with real window/lamp cutouts.',
    'Most familiar bus shape, with fewer ownable details.',
    [layer('wide-bus','primary',wide)])
w,h,y=500,612,204;x=512-w/2
high=bus_transform(basebody,w,h,y)+' '+rect(x+70,y+92,w-140,258,46)+' '+circle(x+106,y+448,35)+' '+circle(x+w-106,y+448,35)
concept('C2-tall-local','Tall local','Little local','02-little-local',
    'A taller cabin with a deep windscreen and a small lavender bumper.',
    'A vertical 500 × 612 silhouette instead of round 1’s square body. Two groups separate the broad body from the flat bumper; the lamps stay circular.',
    'Can feel more like a train; compare the taller windshield at 32 px.',
    [layer('tall-bus','primary',high),layer('bumper','secondary',rect(446,644,132,34,17))])
upper='M382 270 C302 270 252 318 252 404 L252 572 L772 572 L772 404 C772 318 722 270 642 270 Z'
lower='M252 572 L252 650 Q252 716 310 726 L310 764 Q310 790 338 790 L364 790 Q392 790 392 762 L392 734 L632 734 L632 762 Q632 790 660 790 L686 790 Q714 790 714 764 L714 726 Q772 716 772 650 L772 572 Z'
upper+=' '+rect(330,354,364,172,42)
lower+=' '+circle(358,638,35)+' '+circle(666,638,35)
concept('C3-two-tone-local','Two-tone local','Little local','02-little-local',
    'A white cabin over a lavender lower deck, with just two lamps.',
    'The 564 × 520 body is split into two non-overlapping colour groups. The window and lamps are transparent apertures, so dark/mono can change fills without painting fake holes.',
    'More character through colour; the split needs checking with native glass.',
    [layer('lower-deck','secondary',bus_transform(lower,564,520,246)),layer('upper-cabin','primary',bus_transform(upper,564,520,246))])

def render(job):
    source, target, size = job
    subprocess.run(['rsvg-convert','--width',str(size),'--height',str(size),'-o',str(target),str(source)],check=True)


jobs=[]
manifest=[]
for c in concepts:
    folder=ROUND/c['slug']; folder.mkdir(exist_ok=True)
    for i,item in enumerate(c['layers'],1):
        (folder/f'foreground-{i}.svg').write_text(svg([item],palette=c['palette']))
    mapping=[]
    for i,item in enumerate(c['layers'],1):
        mapping.append(f'| {i} | `foreground-{i}.svg` | {item["name"]} | '+ ' | '.join(f'`{c['palette'][t][item["role"]]}`' for t in THEMES)+' |')
    for theme in THEMES:
        source=folder/f'preview-{theme}.svg'
        source.write_text(svg(c['layers'],theme,background=True,palette=c['palette']))
        for size in SIZES:
            jobs.append((source,folder/f'preview-{theme}-{size}.png',size))
    notes=f'''# {c['slug'][:2]} — {c['name']}

{c['pitch']}

{c['difference']}

Parent: [round 1 / {c['parent']}](../../round-1/{c['parent']}/NOTES.md).

## Composer layers

Solid canvas fill: default `{c['palette']['default']['background']}`; dark `{c['palette']['dark']['background']}`; mono/tinted `{c['palette']['tinted']['background']}`. Set the background in Icon Composer; no background SVG is needed. Import only the numbered foreground SVGs in ascending order, all at their original 1024 × 1024 position and scale. Each SVG is one proposed group; {len(c['layers'])} foreground group(s).

| Group (back → front) | File | Content | Default | Dark | Mono/tinted |
|---|---|---|---|---|---|
{chr(10).join(mapping)}

All foreground files contain outlined, flat, solid vector paths on transparency. Apertures are real cutouts. No source mask, stroke, baked lighting, gradients, shadow, raster art, or live fonts. Meaning does not depend on color. The table gives the exact appearance fills, including the reverse-field treatment in A3.

## Review

- Refinement effort: **{c['effort']}**. Design risk: {c['risk']}
- `preview-default-1024.png`, `preview-dark-1024.png`, and `preview-tinted-1024.png` are flat square composites, not native Liquid Glass renders.
- Every appearance also has **180 / 120 / 60 / 32 px** exports. `size-strip.png` combines all three at actual pixel sizes; CSS masking on the HTML page is only a review approximation of the system shape.
- Mono/tinted is a deliberately grayscale source study; the system chooses the final tint. Clear appearances and final glass settings need native Composer review after shortlisting.
- Start with an opaque silhouette; try Composer glass on the broad primary group, keep small detail/specular restrained, and use neutral shadow only if needed. The final material treatment is intentionally open for feedback.
'''
    (folder/'NOTES.md').write_text(notes)
    manifest.append({k:v for k,v in c.items() if k not in ('layers','palette')} | {'groups':len(c['layers']), 'backgrounds':{t:c['palette'][t]['background'] for t in THEMES}, 'layers':[{'file':f'foreground-{i}.svg','name':v['name'],'fills':{t:c['palette'][t][v['role']] for t in THEMES}} for i,v in enumerate(c['layers'],1)]})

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
subprocess.run(['magick','montage',*tiles,'-tile','3x3','-geometry','+12+12','-background','#F3F1F7',str(ROUND/'contact-sheet.png')],check=True)
for tile in tiles: Path(tile).unlink()

(ROUND/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')


def image_data(path):
    return 'data:image/png;base64,'+base64.b64encode(path.read_bytes()).decode()


def image_data(path):
    return 'data:image/png;base64,'+base64.b64encode(path.read_bytes()).decode()


image_pool={}


def preview_image(folder,size,css,label):
    sources={}
    for theme in THEMES:
        key=f'asset-{folder.name}-{theme}-{size}'
        image_pool[key]=folder/f'preview-{theme}-{size}.png'
        sources[theme]=key
    initial=image_data(folder/f'preview-default-{size}.png')
    return f'<img class="icon {css}" width="{size}" height="{size}" alt="{html.escape(label)}" src="{initial}" data-sources="{html.escape(json.dumps(sources),quote=True)}">'


sections=[]
for family,code,parent in [('bu / su','A','05-busu-block'),('Big B','B','01-big-b'),('Little local','C','02-little-local')]:
    cards=[]
    for c in [c for c in concepts if c['family']==family]:
        folder=ROUND/c['slug']
        thumbnails=''.join(f'<figure><img class="icon" width="64" height="64" alt="{html.escape(c["name"])} {theme}" src="{image_data(folder/f"preview-{theme}-120.png")}"><figcaption>{"Mono" if theme=="tinted" else "Dark"}</figcaption></figure>' for theme in ('dark','tinted'))
        cards.append(f'''<article data-id="{c['slug'][:2]}"><div class="name"><h3>{c['slug'][:2]} · {html.escape(c['name'])}</h3><button class="pick" aria-pressed="false" aria-label="Shortlist {c['slug'][:2]}">＋</button></div>
<p class="pitch">{html.escape(c['pitch'])}</p>
{preview_image(folder,1024,'hero',c['name']+' focused appearance')}
<div class="alternate">{thumbnails}</div>
<div class="small"><figure>{preview_image(folder,60,'actual',c['name']+' 60 pixels')}<figcaption>60 px</figcaption></figure><figure>{preview_image(folder,32,'actual',c['name']+' 32 pixels')}<figcaption>32 px</figcaption></figure></div>
<details><summary>180 / 120 px check</summary><div class="large-sizes"><figure>{preview_image(folder,180,'actual',c['name']+' 180 pixels')}<figcaption>180 px</figcaption></figure><figure>{preview_image(folder,120,'actual',c['name']+' 120 pixels')}<figcaption>120 px</figcaption></figure></div></details>
<p class="meta">{len(c['layers'])} SVG group{'s' if len(c['layers'])>1 else ''} · {c['effort']} refinement effort</p><p class="risk"><strong>Watch:</strong> {html.escape(c['risk'])}</p></article>''')
    original=ROOT/'round-1'/parent
    sections.append(f'<section><div class="family"><div><h2>{code} · {html.escape(family)}</h2><p>Three variations from your shortlist</p></div><figure>{preview_image(original,60,"reference","Round 1 "+family)}<figcaption>Round 1</figcaption></figure></div><div class="grid">'+''.join(cards)+'</div></section>')

page='''<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Busu · round 02</title><style>
:root{color-scheme:light dark;--paper:var(--card,#fff);--ink:var(--foreground,#21182d);--quiet:var(--muted-foreground,#73697f);--line:var(--border,#e1dce9)}*{box-sizing:border-box}body{margin:0;color:var(--ink);font:14px/1.5 ui-rounded,"SF Pro Rounded",system-ui,sans-serif}p,h2,h3,figure{margin:0}header{padding:6px 0 20px}.eyebrow{font-size:11px;font-weight:750;letter-spacing:.1em;text-transform:uppercase;color:var(--quiet)}header>p{font-size:17px;letter-spacing:-.02em;margin-top:10px;max-width:660px}.tools{display:flex;flex-wrap:wrap;gap:7px;margin-top:18px}button{font:inherit;font-size:12px;cursor:pointer;border:1px solid var(--line);border-radius:99px;padding:7px 12px;background:var(--paper);color:var(--ink);font-weight:700}button[aria-pressed=true]{background:#6D44B8;border-color:#6D44B8;color:#fff}button:focus-visible,summary:focus-visible{outline:3px solid #BCA6F0;outline-offset:3px}.selection{font-size:12px;color:var(--quiet);margin-top:10px;min-height:20px}section{margin-bottom:30px}.family{display:flex;align-items:center;justify-content:space-between;padding:16px 0}.family h2{font-size:24px;letter-spacing:-.04em}.family p{font-size:12px;color:var(--quiet)}.family figure{display:flex;align-items:center;gap:9px}.reference{width:48px;height:48px}.family figcaption{font-size:10px;color:var(--quiet)}.grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px}article{border:1px solid var(--line);border-radius:20px;padding:16px;min-width:0;background:var(--paper)}.name{display:flex;align-items:center;justify-content:space-between;gap:6px}h3{font-size:16px;letter-spacing:-.025em}.pick{padding:2px 8px;font-size:17px;flex-shrink:0}.pitch{font-size:12px;color:var(--quiet);margin:10px 0 18px;min-height:72px}.icon{display:block;border-radius:23%}.square .icon{border-radius:0}.hero{width:180px;max-width:100%;height:auto;margin:auto}.alternate{display:flex;gap:14px;justify-content:center;margin-top:18px}.alternate img{width:64px;height:64px}figcaption{font-size:10px;color:var(--quiet);text-align:center;margin-top:5px}.small{display:flex;align-items:flex-end;gap:14px;justify-content:center;margin-top:18px}.actual{max-width:none}details{border-top:1px solid var(--line);margin-top:18px;padding-top:12px}summary{cursor:pointer;font-size:11px;color:var(--quiet)}.large-sizes{display:flex;flex-wrap:wrap;gap:14px;align-items:flex-end;margin-top:12px}.meta{font-size:10px;color:var(--quiet);margin-top:16px}.risk{font-size:11px;color:var(--quiet);margin-top:8px}.risk strong{color:var(--ink)}.selected{outline:2px solid #BCA6F0;outline-offset:-2px}.only-picks article:not(.selected){display:none}footer{font-size:12px;color:var(--quiet);padding:0 0 16px}footer p+p{margin-top:10px}@media(max-width:620px){.grid{grid-template-columns:1fr}.pitch{min-height:0}.hero{width:180px}.large-sizes{justify-content:center}.family h2{font-size:23px}.family p{font-size:11px}.family figure{gap:5px}}@media(prefers-color-scheme:dark){:root{--paper:var(--card,#221d2b);--ink:var(--foreground,#f5f0fa);--quiet:var(--muted-foreground,#bdb4c9);--line:var(--border,#3d3548)}}
</style></head><body><header><div class="eyebrow">Busu Cluj · round 02 · your three picks</div><p>Compare the shapes first, then switch the whole sheet to dark or mono. A3 is a colour-only comparison with A1; B3 and C3 introduce a split-colour construction.</p><div class="tools"><button class="appearance" data-theme="default" aria-pressed="true">Default</button><button class="appearance" data-theme="dark" aria-pressed="false">Dark</button><button class="appearance" data-theme="tinted" aria-pressed="false">Mono / tinted</button><button id="crop" aria-pressed="true">Rounded crop</button><button id="sizes" aria-pressed="false">Large size checks</button><button id="filter" aria-pressed="false">Shortlist only</button></div><div class="selection" aria-live="polite">Pick any favourites across the three families. Nothing selected yet.</div></header>
SECTIONS
<footer><p>Each variation has individually saved, outlined 1024 × 1024 SVG groups, a solid background recipe, and default/dark/mono PNGs at 1024 / 180 / 120 / 60 / 32 px. The small checks above are actual pixels. Selections stay in this page session.</p><p>Flat source studies; corner crops here are approximate. Native glass, clear appearances, and group seams still need Icon Composer review. Round 1 is preserved. No final winner or app integration yet.</p></footer><script>
const cards=[...document.querySelectorAll('article')];
function toggle(button,action){button.addEventListener('click',()=>{const on=button.getAttribute('aria-pressed')!=='true';button.setAttribute('aria-pressed',String(on));action(on)})}
for(const button of document.querySelectorAll('.appearance'))button.addEventListener('click',()=>{document.querySelectorAll('.appearance').forEach(b=>b.setAttribute('aria-pressed',String(b===button)));document.querySelectorAll('img[data-sources]').forEach(img=>img.src=document.getElementById(JSON.parse(img.dataset.sources)[button.dataset.theme]).src)});
for(const card of cards)toggle(card.querySelector('.pick'),on=>{card.classList.toggle('selected',on);card.querySelector('.pick').textContent=on?'✓':'＋';const names=cards.filter(c=>c.classList.contains('selected')).map(c=>c.dataset.id);document.querySelector('.selection').textContent=names.length?'Shortlist: '+names.join(' · '):'Pick any favourites across the three families. Nothing selected yet.'});
toggle(document.querySelector('#crop'),on=>document.body.classList.toggle('square',!on));toggle(document.querySelector('#sizes'),on=>document.querySelectorAll('details').forEach(d=>d.open=on));toggle(document.querySelector('#filter'),on=>document.body.classList.toggle('only-picks',on));
window.addEventListener('load',()=>console.log(JSON.stringify({cards:cards.length,images:document.images.length,broken:[...document.images].filter(i=>!i.complete||!i.naturalWidth).length,overflow:document.documentElement.scrollWidth>innerWidth})));
</script></body></html>'''.replace('SECTIONS',''.join(sections))
pool='<div hidden>'+''.join(f'<img id="{key}" src="{image_data(path)}" alt="">' for key,path in image_pool.items())+'</div>'
page=page.replace('<script>',pool+'<script>',1)
(ROUND/'review.html').write_text(page)
transport=page
for folder in [ROUND/c['slug'] for c in concepts]+[ROOT/'round-1'/p for p in ('05-busu-block','01-big-b','02-little-local')]:
    for theme in THEMES:
        for size in SIZES:
            path=folder/f'preview-{theme}-{size}.png'
            transport=transport.replace(image_data(path),str(path))
Path('/tmp/busu-round-2-review-t3.html').write_text(transport)
print(f'Generated {len(concepts)} variants, {sum(len(c["layers"]) for c in concepts)} foreground SVGs, {len(jobs)} PNGs, review page and contact sheet.')
