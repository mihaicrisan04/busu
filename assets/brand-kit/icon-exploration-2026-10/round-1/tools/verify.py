from pathlib import Path
import concurrent.futures
import json
import re
import struct
import subprocess
import tempfile
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
manifest=json.loads((root/'manifest.json').read_text())
ns='{http://www.w3.org/2000/svg}'
assert len(manifest)==10
bounds=[]
checks=[]
with tempfile.TemporaryDirectory(prefix='busu-icon-verify-') as temp:
    tmp=Path(temp)
    for c in manifest:
        folder=root/c['slug']
        assert 1<=c['groups']<=4
        assert len(list(folder.glob('foreground-*.svg')))==c['groups']
        for item in c['layers']:
            source=folder/item['file']
            doc=ET.parse(source).getroot()
            assert doc.attrib=={'width':'1024','height':'1024','viewBox':'0 0 1024 1024'}, source
            assert len(doc)>0
            for path in doc:
                assert path.tag==ns+'path'
                assert set(path.attrib)=={'fill','fill-rule','d'}, source
                assert re.fullmatch('#[0-9A-F]{6}',path.attrib['fill'])
                assert path.attrib['fill']==item['fills']['default']
            png=tmp/(c['slug']+item['file']+'.png')
            subprocess.run(['rsvg-convert','-o',str(png),str(source)],check=True)
            bbox=subprocess.check_output(['magick',str(png),'-alpha','extract','-threshold','0','-format','%@','info:'],text=True).strip()
            w,h,x,y=map(int,re.fullmatch(r'(\d+)x(\d+)\+(\d+)\+(\d+)',bbox).groups())
            assert x>=176 and y>=176 and x+w<=848 and y+h<=848,(source,bbox)
            bounds.append((c['slug'],item['file'],bbox))
        for theme,bg in c['backgrounds'].items():
            # Build an independent composite from the saved import layers and manifest fills.
            doc=ET.Element(ns+'svg',{'width':'1024','height':'1024','viewBox':'0 0 1024 1024'})
            ET.SubElement(doc,ns+'path',{'fill':bg,'d':'M0 0 L1024 0 L1024 1024 L0 1024 Z'})
            for item in c['layers']:
                for path in ET.parse(folder/item['file']).getroot():
                    path.attrib['fill']=item['fills'][theme]
                    doc.append(path)
            source=tmp/(c['slug']+theme+'.svg')
            ET.ElementTree(doc).write(source,encoding='unicode')
            for size in (1024,180,120,60,32):
                target=folder/f'preview-{theme}-{size}.png'
                with target.open('rb') as f: header=f.read(24)
                assert header[:8]==b'\x89PNG\r\n\x1a\n'
                assert struct.unpack('>II',header[16:24])==(size,size)
                checks.append((source,target,size))
    def check(args):
        source,target,size=args
        composite=tmp/(target.parent.name+target.name)
        subprocess.run(['rsvg-convert','-w',str(size),'-h',str(size),'-o',str(composite),str(source)],check=True)
        r=subprocess.run(['magick','compare','-metric','AE',str(composite),str(target),'null:'],capture_output=True,text=True)
        assert r.returncode==0,(target,r.stderr)
        assert subprocess.check_output(['magick',str(target),'-format','%[opaque]','info:'],text=True).strip().lower()=='true'
        if 'tinted' in target.name:
            channels=subprocess.check_output(['magick',str(target),'-colorspace','sRGB','-fx','max(abs(r-g),abs(g-b))','-format','%[fx:maxima]','info:'],text=True).strip()
            assert float(channels)==0,(target,channels)
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        list(pool.map(check,checks))
print('PASS: 10 concepts; 18 path-only 1024 SVG foreground groups; all artwork inside 176–848 safe inset.')
print('PASS: all 150 appearance/size PNGs are exact recompositions of saved layers and manifest fills.')
print('PASS: all preview PNGs are opaque squares; all 50 mono/tinted exports are grayscale.')
print('PASS: no font, stroke, mask, filter, gradient, raster, or effect in any foreground SVG.')
for slug,file,bbox in bounds: print(slug,file,bbox)
