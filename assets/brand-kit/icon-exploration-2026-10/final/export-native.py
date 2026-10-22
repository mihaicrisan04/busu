#!/usr/bin/env python3
"""Export native Composer renders and refresh the app/website icon assets."""
from pathlib import Path
import json
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET

REPO=Path(__file__).resolve().parents[4]
BASE=Path(__file__).resolve().parent
DEVELOPER=Path(subprocess.check_output(['xcode-select','-p'],text=True).strip())
RENDERER=DEVELOPER.parent/'Applications/Icon Composer.app/Contents/Executables/ictool'
RESOURCES=REPO/'apps/ios/Sources/Resources'
NATIVE=BASE/'native'
THEMES={'default':'Default','dark':'Dark','tinted':'TintedDark'}
SIZES=(1024,180,120,60,32)
NS='{http://www.w3.org/2000/svg}'


def run(*args):subprocess.run([str(a) for a in args],check=True,capture_output=True,text=True)


def flat(document,theme,target):
    recipe=json.loads((document/'icon.json').read_text())
    def color(node):
        options=node['fill-specializations']
        entry=next(e for e in options if e.get('appearance','default')==theme)
        return entry['value']['solid']
    def hex_color(encoded):
        channels=encoded.split(':')[1].split(',')[:3]
        return '#'+''.join(f'{round(float(c)*255):02X}' for c in channels)
    root=ET.Element(NS+'svg',{'width':'1024','height':'1024','viewBox':'0 0 1024 1024'})
    ET.SubElement(root,NS+'path',{'fill':hex_color(color(recipe)),'d':'M0 0 L1024 0 L1024 1024 L0 1024 Z'})
    for group in recipe['groups']:
        for layer in group['layers']:
            for path in ET.parse(document/'Assets'/layer['image-name']).getroot():
                path.attrib['fill']=hex_color(color(layer));root.append(path)
    source=target.with_suffix('.svg')
    ET.ElementTree(root).write(source,encoding='unicode')
    run('rsvg-convert','-o',target,source)
    source.unlink()


for environment,name in [('production','AppIcon'),('dev','AppIconDev')]:
    document=RESOURCES/'AppIcons'/f'{name}.icon'
    folder=NATIVE/environment;folder.mkdir(parents=True,exist_ok=True)
    for theme,rendition in THEMES.items():
        native=folder/f'{theme}-1024.png'
        run(RENDERER,document,'--export-image','--output-file',native,'--platform','iOS','--rendition',rendition,'--width','1024','--height','1024','--scale','1','--design-generation','26')
        run('magick',native,'-colorspace','sRGB','-depth','8','-strip',native)
        for size in SIZES[1:]:run('magick',native,'-resize',f'{size}x{size}',folder/f'{theme}-{size}.png')
        flat(document,theme,RESOURCES/'Assets.xcassets'/f'{name}.appiconset'/f'ios-{theme}.png')
    for rendition in ('ClearLight','ClearDark','TintedLight'):
        run(RENDERER,document,'--export-image','--output-file',folder/f'{rendition}-1024.png','--platform','iOS','--rendition',rendition,'--width','1024','--height','1024','--scale','1','--design-generation','26')
        run('magick',folder/f'{rendition}-1024.png','-colorspace','sRGB','-depth','8','-strip',folder/f'{rendition}-1024.png')

images=RESOURCES/'Assets.xcassets/BusuIcon.imageset'
shutil.copyfile(NATIVE/'production/default-1024.png',images/'busu-icon-light.png')
shutil.copyfile(NATIVE/'production/dark-1024.png',images/'busu-icon-dark.png')
run(sys.executable,BASE/'export-android.py')
run(sys.executable,BASE/'export-web.py')
print('Exported native icon families/previews, iOS fallbacks/onboarding, Android vectors, and flat web assets.')
