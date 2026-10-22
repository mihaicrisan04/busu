#!/usr/bin/env python3
"""Export flat web identity assets without Composer lighting or CSS effects."""
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET

BASE = Path(__file__).resolve().parent
REPO = BASE.parents[3]
WEB = REPO / 'apps/landing/public'
DOCUMENT = REPO / 'apps/ios/Sources/Resources/AppIcons/AppIcon.icon'
NS = 'http://www.w3.org/2000/svg'
ET.register_namespace('', NS)


def tag(name):
    return f'{{{NS}}}{name}'


def run(*args):
    subprocess.run([str(arg) for arg in args], check=True, capture_output=True)


def color(node):
    fill = next(item['value']['solid'] for item in node['fill-specializations']
                if item.get('appearance', 'default') == 'default')
    return '#' + ''.join(f'{round(float(value) * 255):02X}'
                         for value in fill.split(':')[1].split(',')[:3])


recipe = json.loads((DOCUMENT / 'icon.json').read_text())


def artwork(shape):
    root = ET.Element(tag('svg'), {
        'width': '1024', 'height': '1024', 'viewBox': '0 0 1024 1024',
    })
    if shape == 'circle':
        ET.SubElement(root, tag('circle'), {'cx': '512', 'cy': '512', 'r': '512', 'fill': color(recipe)})
    else:
        rect = {'width': '1024', 'height': '1024', 'fill': color(recipe)}
        if shape == 'rounded':
            rect['rx'] = '230'
        ET.SubElement(root, tag('rect'), rect)
    for group in recipe['groups']:
        for layer in group['layers']:
            for path in ET.parse(DOCUMENT / 'Assets' / layer['image-name']).getroot():
                path.attrib['fill'] = color(layer)
                root.append(path)
    return ET.ElementTree(root)


artwork('rounded').write(WEB / 'favicon.svg', encoding='utf-8', xml_declaration=True)
with tempfile.TemporaryDirectory(prefix='busu-flat-web-') as directory:
    temporary = Path(directory)
    for shape, filename, size in [('rounded', 'icon.png', 512), ('circle', 'icon-android.png', 512),
                                  ('rounded', 'favicon.png', 64), ('square', 'apple-touch-icon.png', 180)]:
        source = temporary / f'{shape}.svg'
        artwork(shape).write(source, encoding='utf-8', xml_declaration=True)
        run('rsvg-convert', '-w', size, '-h', size, '-o', WEB / filename, source)
        run('magick', WEB / filename, '-colorspace', 'sRGB', '-depth', '8', '-strip', WEB / filename)
    run('magick', WEB / 'icon.png', '-define', 'icon:auto-resize=64,48,32,16', WEB / 'favicon.ico')
    source = temporary / 'rounded.svg'
    social_icon = temporary / 'social-icon.png'
    run('rsvg-convert', '-w', 140, '-h', 140, '-o', social_icon, source)
    for locale in ('ro', 'en'):
        run('magick', BASE / 'website-source' / f'og-{locale}.jpg', '-fill', '#F6F6F6',
            '-draw', 'rectangle 76,146 232,302', social_icon, '-geometry', '+84+154',
            '-composite', '-quality', '95', WEB / f'og-{locale}.jpg')

versions = {name: hashlib.sha256((WEB / name).read_bytes()).hexdigest()[:12]
            for name in ('favicon.ico', 'favicon.svg', 'favicon.png', 'apple-touch-icon.png')}
(REPO / 'apps/landing/src/icon-versions.json').write_text(json.dumps(versions, indent=2) + '\n')
print('Exported flat web icons, circular Android icon, SVG/PNG/ICO favicons, touch icon and social cards.')
