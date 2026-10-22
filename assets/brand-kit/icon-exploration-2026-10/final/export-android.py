#!/usr/bin/env python3
"""Generate flat Android identity resources from the selected Composer layers."""
import json
from pathlib import Path
import xml.etree.ElementTree as ET

BASE = Path(__file__).resolve().parent
REPO = BASE.parents[3]
RESOURCES = REPO / 'apps/android/app/src'
DOCUMENTS = REPO / 'apps/ios/Sources/Resources/AppIcons'
ANDROID = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', ANDROID)


def attribute(name):
    return f'{{{ANDROID}}}{name}'


def write_xml(path, element):
    path.parent.mkdir(parents=True, exist_ok=True)
    ET.indent(element, space='    ')
    ET.ElementTree(element).write(path, encoding='utf-8', xml_declaration=True)
    with path.open('ab') as output:
        output.write(b'\n')


def palette(node, appearance='default'):
    fill = next(item['value']['solid'] for item in node['fill-specializations']
                if item.get('appearance', 'default') == appearance)
    channels = fill.split(':')[1].split(',')[:3]
    return '#' + ''.join(f'{round(float(value) * 255):02X}' for value in channels)


production = json.loads((DOCUMENTS / 'AppIcon.icon/icon.json').read_text())
development = json.loads((DOCUMENTS / 'AppIconDev.icon/icon.json').read_text())
layers = [layer for group in production['groups'] for layer in group['layers']]
paths = []
for layer in layers:
    source = ET.parse(DOCUMENTS / 'AppIcon.icon/Assets' / layer['image-name'])
    paths.append([node.attrib['d'] for node in source.getroot()])


def vector(adaptive=False, monochrome=False, background=False):
    viewport = '1536' if adaptive else '1024'
    size = '108dp' if adaptive else ('24dp' if monochrome else '118dp')
    root = ET.Element('vector', {
        attribute('width'): size,
        attribute('height'): size,
        attribute('viewportWidth'): viewport,
        attribute('viewportHeight'): viewport,
    })
    if background:
        ET.SubElement(root, 'path', {
            attribute('fillColor'): '@color/busu_icon_background',
            attribute('pathData'): 'M0,0H1024V1024H0Z',
        })
    target = root
    if adaptive:
        target = ET.SubElement(root, 'group', {
            attribute('translateX'): '256', attribute('translateY'): '256',
        })
    for name, row in zip(('bu', 'su'), paths):
        fill = '#FFFFFF' if monochrome else f'@color/{"busu_icon" if background else "ic_launcher"}_{name}'
        for path in row:
            ET.SubElement(target, 'path', {
                attribute('fillColor'): fill,
                attribute('fillType'): 'evenOdd',
                attribute('pathData'): path,
            })
    return root


def colors(path, entries):
    root = ET.Element('resources')
    for name, value in entries.items():
        ET.SubElement(root, 'color', {'name': name}).text = value
    write_xml(path, root)


main = RESOURCES / 'main/res'
write_xml(main / 'drawable/ic_launcher_foreground.xml', vector(adaptive=True))
write_xml(main / 'drawable/ic_launcher_monochrome.xml', vector(adaptive=True, monochrome=True))
write_xml(main / 'drawable/ic_busu_monochrome.xml', vector(monochrome=True))
write_xml(main / 'drawable/busu_icon.xml', vector(background=True))

for folder, document in [('main', production), ('debug', development)]:
    rows = [layer for group in document['groups'] for layer in group['layers']]
    entries = {'ic_launcher_background': palette(document)}
    entries.update({f'ic_launcher_{name}': palette(layer) for name, layer in zip(('bu', 'su'), rows)})
    if folder == 'main':
        entries.update({'busu_icon_background': palette(production)})
        entries.update({f'busu_icon_{name}': palette(layer) for name, layer in zip(('bu', 'su'), layers)})
    colors(RESOURCES / folder / 'res/values/colors.xml', entries)

night = {'busu_icon_background': palette(production, 'dark')}
night.update({f'busu_icon_{name}': palette(layer, 'dark') for name, layer in zip(('bu', 'su'), layers)})
colors(main / 'values-night/colors.xml', night)
print('Exported Android adaptive, themed, notification and light/dark welcome vectors; production purple and dev teal.')
